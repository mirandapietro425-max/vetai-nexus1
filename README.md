# Nina — Assistente Android local

Aplicativo Android nativo em Kotlin/Jetpack Compose, planejado para o Moto G84.

## Recursos nesta base
- Chat local com classificador de intenções.
- Lista de apps inicializáveis e abertura pelo nome.
- Pesquisa Google pelo navegador (precisa de internet).
- Atalhos Android para Wi-Fi, Bluetooth, tela, bateria, timer, alarme e calendário.
- Bolha flutuante opcional e arrastável, mediante permissão de sobreposição.
- Memória explícita local em SharedPreferences.
- Pequena base de explicações offline.
- Download manual do modelo Qwen3 GGUF para a pasta privada do app, com progresso consultado pelo DownloadManager do Android; por padrão, o download não usa rede móvel.

## Modelo de linguagem: estado real
O modelo selecionado é Qwen3 0.6B GGUF Q8_0, arquivo oficial de aproximadamente 639 MB, licença Apache 2.0. Fonte: https://huggingface.co/Qwen/Qwen3-0.6B-GGUF. O download é opcional e iniciado pelo usuário dentro do app. O app só considera o arquivo baixado quando ele passa de 600 MB; isso evita confundir um arquivo parcial com um modelo pronto. O DownloadManager é configurado para aguardar uma conexão não tarifada (normalmente Wi-Fi).

**Importante:** baixar o GGUF não significa que a Nina já consiga conversar com ele. A integração do runtime nativo llama.cpp (JNI/NDK ou o binding Android oficial), carregamento do arquivo, prompt de sistema, histórico e geração de tokens ainda precisam ser implementados e testados. Até essa etapa, a conversa aberta continua limitada.

Documentação oficial Android do llama.cpp: https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md. O exemplo Android oficial descreve leitura de metadados GGUF e inferência via facade AiChat.

## Voz e privacidade
O botão de microfone usa o reconhecedor de fala disponível no Android; não é garantidamente offline. Não há escuta permanente por palavra de ativação nesta versão. A memória fica no armazenamento privado do app. A pesquisa externa só abre o navegador quando solicitada.

## Compilar
Abra no Android Studio com JDK 17, Android SDK 35 e Gradle 8.9. A etapa de compilação ainda não foi validada por um build bem-sucedido. O workflow em .github/workflows/android.yml está configurado para gerar um APK debug no GitHub Actions. A compilação ainda precisa ser confirmada.

## Limites do Android
Apps comuns não têm controle irrestrito do sistema. A Nina usa intents oficiais e permissões explícitas. A consulta de apps está limitada aos aplicativos que declaram uma atividade de inicialização.
