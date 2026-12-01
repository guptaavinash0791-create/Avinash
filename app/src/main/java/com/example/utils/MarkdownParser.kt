package com.example.utils

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class BulletItem(val text: String) : MarkdownBlock
    data class NumberedItem(val number: String, val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
}

object MarkdownParser {
    private val numberedRegex = Regex("""^(\d+)[.)]\s+(.*)$""")
    private val headingRegex = Regex("""^(#{1,3})\s+(.*)$""")

    fun parse(input: String): List<MarkdownBlock> {
        if (input.isBlank()) return emptyList()

        val blocks = mutableListOf<MarkdownBlock>()
        val lines = input.replace("\r\n", "\n").split("\n")
        val paragraphBuffer = StringBuilder()
        val codeBuffer = StringBuilder()
        var inCodeBlock = false
        var codeLanguage = ""

        fun flushParagraph() {
            if (paragraphBuffer.isNotEmpty()) {
                blocks.add(MarkdownBlock.Paragraph(paragraphBuffer.toString().trimEnd()))
                paragraphBuffer.clear()
            }
        }

        for (line in lines) {
            val trimmedStart = line.trimStart()
            if (trimmedStart.startsWith("```")) {
                if (!inCodeBlock) {
                    flushParagraph()
                    inCodeBlock = true
                    codeLanguage = trimmedStart.removePrefix("```").trim()
                    codeBuffer.clear()
                } else {
                    blocks.add(
                        MarkdownBlock.CodeBlock(
                            language = codeLanguage.ifBlank { "code" },
                            code = codeBuffer.toString().trimEnd('\n')
                        )
                    )
                    inCodeBlock = false
                    codeLanguage = ""
                    codeBuffer.clear()
                }
                continue
            }

            if (inCodeBlock) {
                codeBuffer.append(line).append('\n')
                continue
            }

            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                flushParagraph()
                continue
            }

            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                flushParagraph()
                blocks.add(
                    MarkdownBlock.Heading(
                        level = headingMatch.groupValues[1].length,
                        text = headingMatch.groupValues[2].trim()
                    )
                )
                continue
            }

            if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) {
                flushParagraph()
                blocks.add(MarkdownBlock.BulletItem(trimmed.drop(2).trim()))
                continue
            }

            val numberedMatch = numberedRegex.matchEntire(trimmed)
            if (numberedMatch != null) {
                flushParagraph()
                blocks.add(
                    MarkdownBlock.NumberedItem(
                        number = numberedMatch.groupValues[1],
                        text = numberedMatch.groupValues[2].trim()
                    )
                )
                continue
            }

            if (paragraphBuffer.isNotEmpty()) {
                paragraphBuffer.append('\n')
            }
            paragraphBuffer.append(line)
        }

        if (inCodeBlock) {
            // Gracefully render unclosed code block while streaming
            blocks.add(
                MarkdownBlock.CodeBlock(
                    language = codeLanguage.ifBlank { "code" },
                    code = codeBuffer.toString().trimEnd('\n')
                )
            )
        }
        flushParagraph()

        return blocks
    }
}
