# Nina — Assistente Android local

Base Android nativa para Moto G84. Esta primeira versão implementa interface, rede neural pequena de classificação de intenções treinada localmente, consulta/abertura de apps, pesquisa Google no navegador, atalhos para timer/alarme/calendário e bolha flutuante opcional.

**Limite desta versão:** ainda não contém um LLM local. A rede neural é um classificador de comandos, não conversa geral. Próxima etapa: integrar runtime GGUF (llama.cpp) e download opcional de modelo pequeno, sem API de LLM. Reconhecimento de voz usa o serviço de fala do Android e pode não ser offline. Palavra de ativação contínua ainda não implementada.

Abra no Android Studio com JDK 17 e SDK 35. O workflow Android gera APK debug. O Android não permite controle total do sistema a apps comuns; a Nina usa intents e permissões oficiais.
