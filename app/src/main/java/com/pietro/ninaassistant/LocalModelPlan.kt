package com.pietro.ninaassistant

/** Configuração do modelo público que será executado localmente pelo llama.cpp. */
object LocalModelPlan {
    const val MODEL_NAME = "Qwen3 0.6B GGUF Q8_0"
    const val MODEL_FILE = "Qwen3-0.6B-Q8_0.gguf"
    const val MODEL_BYTES_APPROX = 639_000_000L
    const val SOURCE_URL = "https://huggingface.co/Qwen/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q8_0.gguf?download=true"
}
