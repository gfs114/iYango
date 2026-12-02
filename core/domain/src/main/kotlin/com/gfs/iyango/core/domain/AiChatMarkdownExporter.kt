package com.gfs.iyango.core.domain

/**
 * 纯领域会话 Markdown 导出格式化器。
 */
object AiChatMarkdownExporter {

    fun formatSessionMarkdown(
        title: String,
        messages: List<PersistedAiChatMessage>,
    ): String {
        val cleanTitle = stripBullets(title.trim().ifEmpty { "AI 对话记录" })
        val sb = StringBuilder()
        sb.append("# ").append(cleanTitle).append("\n\n")
        messages.forEachIndexed { index, msg ->
            if (msg.role == AiChatRole.TOOL) return@forEachIndexed
            val heading = when (msg.role) {
                AiChatRole.USER -> "## 我"
                AiChatRole.ASSISTANT -> "## AI 助理"
                AiChatRole.TOOL -> "## 工具"
            }
            sb.append(heading).append("\n\n")
            val body = stripBullets(msg.text.trim())
            if (body.isNotEmpty()) {
                sb.append(body).append("\n\n")
            }
            if (msg.sources.isNotEmpty()) {
                sb.append("### 参考来源\n\n")
                msg.sources.forEach { src ->
                    val label = stripBullets(src.title.ifBlank { src.siteName.ifBlank { src.url } })
                    sb.append("- [").append(label).append("](").append(src.url).append(")\n")
                }
                sb.append("\n")
            }
            if (index == messages.lastIndex) {
                // Keep trailing spacing clean without extra separator
            }
        }
        return sb.toString().trimEnd() + "\n"
    }

    private fun stripBullets(text: String): String =
        text.replace('·', ' ').replace("• ", "").replace('•', ' ')
}
