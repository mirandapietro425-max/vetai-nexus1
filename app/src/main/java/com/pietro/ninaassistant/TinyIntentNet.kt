package com.pietro.ninaassistant

import kotlin.math.exp
import kotlin.math.max
import kotlin.random.Random

/** MLP bag-of-words treinada localmente para rotear comandos. Não é um LLM. */
class TinyIntentNet {
    private val labels = listOf("OPEN_APP", "SEARCH", "TIMER", "ALARM", "CALENDAR", "SHOW_BUBBLE", "HIDE_BUBBLE", "HELP", "CHAT")
    private val size = 256; private val hidden = 32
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
        "ajuda comandos funções o que você faz" to "HELP",
        "oi olá bom dia tudo bem conversar" to "CHAT",
        "me explica uma dúvida quero saber sobre" to "CHAT"
    )
    init { train(140, 0.035) }
    private fun vector(s: String): DoubleArray {
        val v = DoubleArray(size)
        Regex("[\\p{L}\\p{N}]+").findAll(s.lowercase()).forEach { m ->
            var h = 0x811c9dc5.toInt(); m.value.forEach { h = (h xor it.code) * 16777619 }
            v[(h and Int.MAX_VALUE) % size] += 1.0
        }
        val sum = max(1.0, v.sum()); return DoubleArray(size) { v[it] / sum }
    }
    private fun forward(x: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val h = DoubleArray(hidden) { j -> max(0.0, b1[j] + (0 until size).sumOf { i -> w1[j][i] * x[i] }) }
        val z = DoubleArray(labels.size) { k -> b2[k] + (0 until hidden).sumOf { j -> w2[k][j] * h[j] } }
        val mx = z.maxOrNull() ?: 0.0; val e = DoubleArray(z.size) { exp(z[it] - mx) }; val sum = e.sum().coerceAtLeast(1e-12)
        return h to DoubleArray(e.size) { e[it] / sum }
    }
    private fun train(epochs: Int, lr: Double) {
        val data = examples.map { vector(it.first) to labels.indexOf(it.second) }
        repeat(epochs) { data.forEach { (x, target) ->
            val (h, p) = forward(x); val d2 = DoubleArray(labels.size) { k -> p[k] - if (k == target) 1.0 else 0.0 }
            val d1 = DoubleArray(hidden) { j -> if (h[j] <= 0) 0.0 else labels.indices.sumOf { k -> d2[k] * w2[k][j] } }
            for (k in labels.indices) { for (j in 0 until hidden) w2[k][j] -= lr * d2[k] * h[j]; b2[k] -= lr * d2[k] }
            for (j in 0 until hidden) { for (i in 0 until size) w1[j][i] -= lr * d1[j] * x[i]; b1[j] -= lr * d1[j] }
        } }
    }
    fun classify(text: String): Pair<String, Double> { val p = forward(vector(text)).second; val i = p.indices.maxByOrNull { p[it] } ?: labels.lastIndex; return labels[i] to p[i] }
}
