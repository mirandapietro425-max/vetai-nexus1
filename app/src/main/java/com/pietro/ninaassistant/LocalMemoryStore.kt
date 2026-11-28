package com.pietro.ninaassistant

import android.content.Context
import org.json.JSONArray

/**
 * Memória adaptativa local da Nina.
 *
 * Aprende apenas quando a pessoa sinaliza claramente uma preferência,
 * um fato sobre si/projeto ou uma correção. Não grava toda a conversa.
 * Os dados ficam no SharedPreferences privado do aplicativo.
 */
class LocalMemoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("nina_local_memory", Context.MODE_PRIVATE)

    @Synchronized fun remember(value: String): Boolean {
        val clean = value.trim().take(240)
        if (clean.length < 3) return false
        val items = memories().toMutableList()
        if (items.none { it.equals(clean, ignoreCase = true) }) items.add(clean)
        prefs.edit().putString("memories", JSONArray(items.takeLast(150)).toString()).apply()
        return true
    }

    /**
     * Extrai aprendizado de mensagens explícitas. Retorna a categoria aprendida
     * ou null quando a mensagem não contém um sinal claro de aprendizado.
     */
    @Synchronized fun learnFromUserMessage(message: String): String? {
        val clean = message.trim().replace(Regex("\\s+"), " ")
        if (clean.length !in 5..400) return null
        val lower = clean.lowercase()
        // Evita guardar automaticamente conteúdo altamente pessoal/sensível.
        val sensitive = listOf("senha", "password", "cpf", "cartão de crédito", "numero do cartão",
            "número do cartão", "diagnóstico", "doença", "remédio", "medicação", "endereço da minha casa")
        if (sensitive.any { lower.contains(it) }) return null

        val patterns = listOf(
            "preferência" to Regex("^(eu prefiro|prefiro|gosto mais de|para mim é melhor)\\s+(.+)$", RegexOption.IGNORE_CASE),
            "gosto" to Regex("^(eu gosto de|gosto de|adoro|não gosto de|nao gosto de|detesto)\\s+(.+)$", RegexOption.IGNORE_CASE),
            "projeto" to Regex("^(meu projeto é|estou criando|estou desenvolvendo|meu aplicativo é|meu app é)\\s+(.+)$", RegexOption.IGNORE_CASE),
            "objetivo" to Regex("^(meu objetivo é|quero aprender|estou estudando|estou me preparando para)\\s+(.+)$", RegexOption.IGNORE_CASE),
            "correção" to Regex("^(correção:|corrigindo:|na verdade,|não é isso,|nao e isso,)\\s*(.+)$", RegexOption.IGNORE_CASE),
            "instrução" to Regex("^(quando eu pedir|quando eu disser|da próxima vez|nas próximas respostas)\\s+(.+)$", RegexOption.IGNORE_CASE)
        )
        for ((category, regex) in patterns) {
            if (regex.containsMatchIn(clean)) {
                val tagged = "[$category] $clean"
                return if (remember(tagged)) category else null
            }
        }
        return null
    }

    @Synchronized fun memories(): List<String> {
        val raw = prefs.getString("memories", "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
        } catch (_: Exception) { emptyList() }
    }

    /** Recupera memórias por palavras em comum para anexar ao contexto do modelo local. */
    @Synchronized fun contextFor(query: String, limit: Int = 8): String {
        val terms = query.lowercase().split(Regex("\\W+")).filter { it.length > 2 }.toSet()
        val all = memories()
        val ranked = all.map { item ->
            val text = item.lowercase()
            val score = if (terms.isEmpty()) 0 else terms.count { text.contains(it) }
            item to score
        }.filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
        return ranked.joinToString("\\n") 
    }

    @Synchronized fun search(query: String): List<String> {
        val context = contextFor(query)
        return if (context.isBlank()) emptyList() else context.split("\\n")
    }

    @Synchronized fun forgetAll() { prefs.edit().remove("memories").apply() }
}
