package com.pietro.ninaassistant

/** Pequena base de explicações offline; não substitui um modelo de linguagem. */
object LocalKnowledge {
    private val entries = listOf(
        Triple(listOf("gravidade", "gravitação"), "A gravidade é a interação de atração entre corpos que possuem massa. Na Terra, ela nos mantém próximos ao solo e faz os objetos caírem em direção ao centro do planeta.", "física"),
        Triple(listOf("fotossíntese"), "Fotossíntese é o processo em que plantas, algas e algumas bactérias usam energia luminosa para transformar água e dióxido de carbono em matéria orgânica, liberando oxigênio em muitos desses organismos.", "biologia"),
        Triple(listOf("mitose"), "Mitose é a divisão celular que produz duas células-filhas com, em geral, o mesmo número de cromossomos da célula original. Ela participa do crescimento e da renovação de tecidos.", "biologia"),
        Triple(listOf("inteligência artificial", " ia "), "Inteligência artificial é uma área da computação que cria sistemas capazes de executar tarefas como reconhecer padrões, interpretar linguagem, fazer previsões e apoiar decisões. Os resultados dependem dos dados e do modelo.", "tecnologia"),
        Triple(listOf("internet", "web"), "A internet é uma rede mundial de redes de computadores que trocam dados usando protocolos como TCP/IP. A Web é um dos serviços que funcionam sobre a internet.", "tecnologia"),
        Triple(listOf("programação", "javascript", "kotlin"), "Programar é escrever instruções que um computador pode executar. Linguagens como Kotlin e JavaScript oferecem recursos diferentes, mas ambas permitem organizar dados, criar funções e controlar o fluxo de um programa.", "tecnologia"),
        Triple(listOf("sistema solar", "planetas"), "O Sistema Solar é formado pelo Sol e pelos corpos que orbitam sua gravidade, incluindo oito planetas, planetas anões, luas, asteroides e cometas.", "astronomia"),
        Triple(listOf("água", "h2o"), "A molécula de água é H₂O: cada molécula tem dois átomos de hidrogênio ligados a um átomo de oxigênio. A distribuição desigual de cargas torna a molécula polar.", "química")
    )

    fun answer(question: String): String? {
        val q = " " + question.lowercase() + " "
        val entry = entries.firstOrNull { row -> row.first.any { key -> q.contains(key) } } ?: return null
        return entry.second + "\\n\\nTema: " + entry.third + "."
    }
}
