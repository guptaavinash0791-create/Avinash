package com.example.services

import com.example.types.AIProviderType
import com.example.types.AIRequestConfig
import com.example.types.AIStreamEvent
import com.example.types.Message
import kotlinx.coroutines.flow.Flow

/**
 * Modular AI provider contract so future phases can plug in additional
 * cloud or on-device inference providers seamlessly.
 */
interface AIService {
    val providerType: AIProviderType

    fun streamChatReply(
        history: List<Message>,
        userPrompt: String,
        config: AIRequestConfig,
        apiKey: String
    ): Flow<AIStreamEvent>
}

class AIServiceRegistry(
    services: List<AIService>
) {
    private val serviceMap = services.associateBy { it.providerType }

    fun getService(providerType: AIProviderType): AIService {
        return serviceMap[providerType]
            ?: serviceMap.values.firstOrNull()
            ?: error("No AIService registered")
    }
}
