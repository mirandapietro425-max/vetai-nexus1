package com.pietro.ninaassistant

/**
 * Metadados do modelo candidato. O runtime llama.cpp ainda será integrado numa etapa
 * separada; manter os dados aqui evita fingir que o modelo já está carregado.
 */
object LocalModelPlan {
    const val MODEL_NAME = "Qwen3 0.6B GGUF"
    const val MODEL_FILE = "Qwen3-0.6B-Q4_0.gguf"
    const val MODEL_BYTES_APPROX = 450_000_000L
    const val SOURCE_URL = "https://huggingface.co/ggml-org/Qwen3-0.6B-GGUF"
}
