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
- Rede MLP de intenções com atualização de pesos por gradiente e persistência local.
- Feedback explícito: confirmação de classificação e correção de rótulo pelo usuário, com atualização adicional dos pesos.
- Painel de aprendizado com contagem de treinos, confirmações e correções.
- Painel opcional de estatísticas de uso dos últimos 7 dias, agregado por aplicativo/categoria, após autorização especial do Android.
- Download manual do modelo Qwen3 GGUF para a pasta privada do app, com progresso consultado pelo DownloadManager do Android; por padrão, o download não usa rede móvel.

## Modelo de linguagem: estado real
O modelo selecionado é Qwen3 0.6B GGUF Q8_0, arquivo oficial de aproximadamente 639 MB, licença Apache 2.0. Fonte: https://huggingface.co/Qwen/Qwen3-0.6B-GGUF. O download é opcional e iniciado pelo usuário dentro do app. O app só considera o arquivo baixado quando ele passa de 600 MB; isso evita confundir um arquivo parcial com um modelo pronto. O DownloadManager é configurado para aguardar uma conexão não tarifada (normalmente Wi-Fi).

**Importante:** baixar o GGUF não significa que a Nina já consiga conversar com ele. A integração do runtime nativo llama.cpp (JNI/NDK ou o binding Android oficial), carregamento do arquivo, prompt de sistema, histórico e geração de tokens ainda precisam ser implementados e testados. Até essa etapa, a conversa aberta continua limitada.

Documentação oficial Android do llama.cpp: https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md. O exemplo Android oficial descreve leitura de metadados GGUF e inferência via facade AiChat.

## Aprendizado online e estatísticas de uso
A MLP pequena classifica intenções em nove categorias. Ela já tem um conjunto inicial de exemplos e pode atualizar pesos por retropropagação quando uma regra identifica um comando, ou quando o usuário confirma/corrige explicitamente a classificação. Os pesos e contadores ficam no SharedPreferences privado do app. Isso não atualiza os pesos do Qwen3; o modelo generativo ainda não está integrado.

O painel de uso consulta apenas o tempo em primeiro plano informado pelo UsageStatsManager para os últimos sete dias. A autorização é opcional e concedida manualmente em Acesso ao uso nas configurações do Android. O app mostra nomes de aplicativos e categorias aproximadas. Não lê conteúdo de tela, mensagens, notificações ou teclas, e não envia essas estatísticas para servidores.

## Voz e privacidade
O botão de microfone usa o reconhecedor de fala disponível no Android; não é garantidamente offline. Não há escuta permanente por palavra de ativação nesta versão. A memória fica no armazenamento privado do app. A pesquisa externa só abre o navegador quando solicitada.

## Compilar
Abra no Android Studio com JDK 17, Android SDK 35 e Gradle 8.9. A etapa de compilação ainda não foi validada por um build bem-sucedido. O workflow em .github/workflows/android.yml instala diretamente platform-tools, Android 35 e Build Tools 35 usando sdkmanager; essa alteração evita a instalação do pacote legado `tools` que estava interrompendo a etapa de preparação do SDK. O próximo push deverá confirmar se a compilação completa passa.

## Limites do Android
Apps comuns não têm controle irrestrito do sistema. A Nina usa intents oficiais e permissões explícitas. A consulta de apps está limitada aos aplicativos que declaram uma atividade de inicialização.
