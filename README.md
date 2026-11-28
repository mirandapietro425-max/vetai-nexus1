# Nina — Assistente Android local

Aplicativo Android nativo em Kotlin/Jetpack Compose, planejado para o Moto G84.

## Recursos desta base
- Chat local com interface nativa.
- Classificador MLP de intenções treinado localmente com exemplos incluídos no app.
- Lista de apps inicializáveis e abertura pelo nome.
- Pesquisa Google pelo navegador (a pesquisa precisa de internet).
- Atalhos Android para Wi-Fi, Bluetooth, tela, bateria, timer, alarme e calendário.
- Bolha flutuante opcional, mediante permissão de sobreposição.
- Memória explícita local: “lembra que ...”, “o que você lembra?” e apagar memórias.
- Pequena base de explicações offline sobre temas escolares e tecnologia.

## Inteligência: limites transparentes
A MLP é um classificador de comandos, não um modelo de linguagem. A base de conhecimento offline responde apenas a alguns assuntos. A conversa aberta ainda não está disponível nesta versão.

Modelo candidato para a próxima etapa: Qwen3 0.6B GGUF Q4_0 (aprox. 429 MB), executado localmente por llama.cpp. A integração nativa do runtime ainda não foi concluída. Documentação oficial do llama.cpp para Android: https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md. Modelo GGUF: https://huggingface.co/ggml-org/Qwen3-0.6B-GGUF.

## Voz e privacidade
O botão de microfone usa o reconhecedor de fala disponível no Android; esse serviço pode depender da configuração de reconhecimento do aparelho e não é garantidamente offline. Não há escuta permanente por palavra de ativação nesta versão. A memória é armazenada em SharedPreferences no próprio app.

## Compilar
Abra no Android Studio com JDK 17, Android SDK 35 e Gradle 8.9. O workflow em .github/workflows/android.yml gera um APK debug no GitHub Actions.

## Limites do Android
Apps comuns não têm controle irrestrito do sistema. A Nina usa intents oficiais e permissões explícitas. A consulta de apps está limitada aos aplicativos que declaram uma atividade de inicialização.