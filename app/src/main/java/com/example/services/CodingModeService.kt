package com.example.services

import com.example.types.CodingActionType
import com.example.types.CodingLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages Mikasa AI Coding Mode state and builds structured prompts for
 * debugging, refactoring, optimization, and language conversions.
 */
class CodingModeService {

    private val _selectedLanguage = MutableStateFlow(CodingLanguage.KOTLIN)
    val selectedLanguage: StateFlow<CodingLanguage> = _selectedLanguage.asStateFlow()

    private val _selectedAction = MutableStateFlow(CodingActionType.EXPLAIN)
    val selectedAction: StateFlow<CodingActionType> = _selectedAction.asStateFlow()

    fun setLanguage(language: CodingLanguage) {
        _selectedLanguage.value = language
    }

    fun setAction(action: CodingActionType) {
        _selectedAction.value = action
    }

    fun buildCodingPrompt(
        codeOrQuestion: String,
        language: CodingLanguage = _selectedLanguage.value,
        action: CodingActionType = _selectedAction.value,
        targetConversionLanguage: CodingLanguage? = null
    ): String {
        val input = codeOrQuestion.trim()
        val conversionClause = if (action == CodingActionType.CONVERT_LANGUAGE && targetConversionLanguage != null) {
            "Convert from ${language.label} to ${targetConversionLanguage.label}."
        } else {
            "Primary Language: ${language.label}."
        }

        return buildString {
            appendLine("Coding Mode ($conversionClause | Task: ${action.label}):")
            appendLine(action.promptPrefix)
            appendLine()
            appendLine(input)
            appendLine()
            appendLine("Response guidelines:")
            appendLine("- Use clean Markdown fenced code blocks (```${language.label.lowercase()}).")
            appendLine("- Give a concise explanation, highlight key edge cases, and include 1-2 quick test examples.")
        }.trim()
    }
}
