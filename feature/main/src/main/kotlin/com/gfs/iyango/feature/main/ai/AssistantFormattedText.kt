package com.gfs.iyango.feature.main.ai

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gfs.iyango.core.designsystem.liquidglass.GlassMaterial
import com.gfs.iyango.core.designsystem.liquidglass.GlassSurface
import com.gfs.iyango.core.designsystem.theme.LocalBrand
import java.util.Locale
import kotlinx.coroutines.delay

internal sealed interface FormattedBlock {
    data class Heading(val level: Int, val text: String) : FormattedBlock
    data class Paragraph(val text: String) : FormattedBlock
    data class CodeBlock(val language: String, val code: String) : FormattedBlock
    data class MathBlock(val rawLatex: String) : FormattedBlock
    data class Quote(val lines: List<String>) : FormattedBlock
    data class BulletList(val items: List<String>) : FormattedBlock
    data class OrderedList(val items: List<Pair<Int, String>>) : FormattedBlock
    data object Divider : FormattedBlock
    data class Table(
        val headers: List<String>,
        val rows: List<List<String>>,
    ) : FormattedBlock
}

private val TABLE_SEPARATOR_CELL_REGEX = Regex("^:?-{2,}:?$")
private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.+)$")
private val ORDERED_LIST_REGEX = Regex("^(\\d+)[.)]\\s+(.+)$")
private val BULLET_LIST_REGEX = Regex("^[-*+]\\s+(.+)$")
private val DIVIDER_REGEX = Regex("^([-*_])\\1{2,}$")

internal fun parseAssistantMarkdownBlocks(raw: String): List<FormattedBlock> {
    if (raw.isEmpty()) return emptyList()
    val lines = raw.lines()
    val blocks = mutableListOf<FormattedBlock>()
    val paragraphLines = mutableListOf<String>()
    var i = 0

    fun flushParagraph() {
        while (paragraphLines.isNotEmpty() && paragraphLines.first().isBlank()) {
            paragraphLines.removeAt(0)
        }
        while (paragraphLines.isNotEmpty() && paragraphLines.last().isBlank()) {
            paragraphLines.removeAt(paragraphLines.lastIndex)
        }
        if (paragraphLines.isNotEmpty()) {
            blocks += FormattedBlock.Paragraph(paragraphLines.joinToString("\n"))
            paragraphLines.clear()
        }
    }

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        // 围栏代码块（支持流式未闭合）
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
            flushParagraph()
            val fence = if (trimmed.startsWith("~~~")) "~~~" else "```"
            val lang = trimmed.removePrefix(fence).trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                codeLines += lines[i]
                i++
            }
            if (i < lines.size && lines[i].trim().startsWith(fence)) {
                i++
            }
            blocks += FormattedBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n"))
            continue
        }

        // 块级 LaTeX 公式（$$...$$ 或 \[...\]）
        if (trimmed.startsWith("$$") || trimmed.startsWith("\\[")) {
            flushParagraph()
            val isBracket = trimmed.startsWith("\\[")
            val openTok = if (isBracket) "\\[" else "$$"
            val closeTok = if (isBracket) "\\]" else "$$"
            val afterOpen = trimmed.removePrefix(openTok)
            val closeIdx = afterOpen.indexOf(closeTok)
            if (closeIdx >= 0) {
                val content = afterOpen.substring(0, closeIdx).trim()
                if (content.isNotEmpty()) {
                    blocks += FormattedBlock.MathBlock(content)
                }
                i++
                continue
            }
            val mathLines = mutableListOf<String>()
            if (afterOpen.isNotBlank()) mathLines += afterOpen.trim()
            i++
            while (i < lines.size) {
                val nextTrimmed = lines[i].trim()
                val endPos = nextTrimmed.indexOf(closeTok)
                if (endPos >= 0) {
                    val tail = nextTrimmed.substring(0, endPos).trim()
                    if (tail.isNotEmpty()) mathLines += tail
                    i++
                    break
                }
                mathLines += lines[i]
                i++
            }
            val joined = mathLines.joinToString("\n").trim()
            if (joined.isNotEmpty()) {
                blocks += FormattedBlock.MathBlock(joined)
            }
            continue
        }

        // 空行分段
        if (trimmed.isEmpty()) {
            flushParagraph()
            i++
            continue
        }

        // 分割线
        if (DIVIDER_REGEX.matches(trimmed.replace(" ", ""))) {
            flushParagraph()
            blocks += FormattedBlock.Divider
            i++
            continue
        }

        // 标题
        HEADING_REGEX.matchEntire(trimmed)?.let { match ->
            flushParagraph()
            blocks += FormattedBlock.Heading(
                level = match.groupValues[1].length.coerceIn(1, 6),
                text = match.groupValues[2].trim(),
            )
            i++
            continue
        }

        // 表格
        if (i + 1 < lines.size && isPotentialTableRow(line) && isTableSeparatorLine(lines[i + 1])) {
            val headers = splitTableRow(line)
            if (headers.isNotEmpty()) {
                flushParagraph()
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && isPotentialTableRow(lines[i])) {
                    val cells = splitTableRow(lines[i])
                    if (cells.isEmpty()) break
                    rows += normalizeRowCells(cells, headers.size)
                    i++
                }
                blocks += FormattedBlock.Table(headers = headers, rows = rows)
                continue
            }
        }

        // 引用块
        if (trimmed.startsWith(">")) {
            flushParagraph()
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines += lines[i].trim().removePrefix(">").trimStart()
                i++
            }
            blocks += FormattedBlock.Quote(quoteLines)
            continue
        }

        // 无序列表
        if (BULLET_LIST_REGEX.matches(trimmed)) {
            flushParagraph()
            val items = mutableListOf<String>()
            while (i < lines.size) {
                val m = BULLET_LIST_REGEX.matchEntire(lines[i].trim()) ?: break
                items += m.groupValues[1].trim()
                i++
            }
            blocks += FormattedBlock.BulletList(items)
            continue
        }

        // 有序列表
        if (ORDERED_LIST_REGEX.matches(trimmed)) {
            flushParagraph()
            val items = mutableListOf<Pair<Int, String>>()
            while (i < lines.size) {
                val m = ORDERED_LIST_REGEX.matchEntire(lines[i].trim()) ?: break
                val num = m.groupValues[1].toIntOrNull() ?: (items.size + 1)
                items += num to m.groupValues[2].trim()
                i++
            }
            blocks += FormattedBlock.OrderedList(items)
            continue
        }

        paragraphLines += line
        i++
    }
    flushParagraph()
    return blocks
}

internal fun parseInlineBoldAnnotated(raw: String): AnnotatedString =
    parseInlineMarkdownAnnotated(
        raw = raw,
        codeBackground = Color(0x18000000),
        codeColor = Color.Unspecified,
        linkColor = Color(0xFF0A59F7),
    )

internal fun parseInlineMarkdownAnnotated(
    raw: String,
    codeBackground: Color,
    codeColor: Color,
    linkColor: Color,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < raw.length) {
        // 1. 行内代码 `...`
        if (raw[i] == '`') {
            val close = raw.indexOf('`', i + 1)
            if (close > i + 1) {
                val inner = raw.substring(i + 1, close)
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBackground,
                        color = codeColor,
                    ),
                ) {
                    append(" $inner ")
                }
                i = close + 1
                continue
            }
        }

        // 2. Markdown 链接 [text](https://...)
        if (raw[i] == '[') {
            val labelEnd = raw.indexOf(']', i + 1)
            if (labelEnd > i + 1 && labelEnd + 1 < raw.length && raw[labelEnd + 1] == '(') {
                val urlEnd = raw.indexOf(')', labelEnd + 2)
                if (urlEnd > labelEnd + 2) {
                    val label = raw.substring(i + 1, labelEnd)
                    val url = raw.substring(labelEnd + 2, urlEnd).trim()
                    if (isSafeHttpUrl(url)) {
                        withLink(
                            LinkAnnotation.Url(
                                url = url,
                                styles = TextLinkStyles(
                                    style = SpanStyle(
                                        color = linkColor,
                                        textDecoration = TextDecoration.Underline,
                                    ),
                                ),
                            ),
                        ) {
                            append(label)
                        }
                        i = urlEnd + 1
                        continue
                    }
                }
            }
        }

        // 3. 加粗 **text**
        if (raw.startsWith("**", i)) {
            val close = raw.indexOf("**", i + 2)
            if (close > i + 2) {
                val inner = raw.substring(i + 2, close)
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(parseInlineMarkdownAnnotated(inner, codeBackground, codeColor, linkColor))
                }
                i = close + 2
                continue
            }
        }

        // 4. 删除线 ~~text~~
        if (raw.startsWith("~~", i)) {
            val close = raw.indexOf("~~", i + 2)
            if (close > i + 2) {
                val inner = raw.substring(i + 2, close)
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    append(parseInlineMarkdownAnnotated(inner, codeBackground, codeColor, linkColor))
                }
                i = close + 2
                continue
            }
        }

        // 5. 斜体 *text*（非 ** 开头）
        if (raw[i] == '*' && !raw.startsWith("**", i)) {
            val close = findSingleAsteriskClose(raw, i + 1)
            if (close > i + 1) {
                val inner = raw.substring(i + 1, close)
                if (!inner.startsWith(" ") && !inner.endsWith(" ")) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(parseInlineMarkdownAnnotated(inner, codeBackground, codeColor, linkColor))
                    }
                    i = close + 1
                    continue
                }
            }
        }

        // 6. 行内公式 $expr$
        if (raw[i] == '$' && (i + 1 < raw.length && raw[i + 1] != '$') && (i == 0 || raw[i - 1] != '\\')) {
            val close = findClosingDollar(raw, i + 1)
            if (close > i + 1) {
                val expr = raw.substring(i + 1, close).trim()
                if (expr.isNotEmpty() && !expr.first().isDigit()) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = codeBackground,
                            color = codeColor,
                        ),
                    ) {
                        append(formatLightweightLatex(expr))
                    }
                    i = close + 1
                    continue
                }
            }
        }

        append(raw[i])
        i++
    }
}

private fun isSafeHttpUrl(url: String): Boolean {
    val lower = url.lowercase(Locale.ROOT)
    return lower.startsWith("https://") || lower.startsWith("http://")
}

private fun findSingleAsteriskClose(raw: String, fromIndex: Int): Int {
    var idx = fromIndex
    while (idx < raw.length) {
        if (raw[idx] == '*' && !raw.startsWith("**", idx) && (idx == 0 || raw[idx - 1] != '*')) {
            return idx
        }
        idx++
    }
    return -1
}

private fun findClosingDollar(raw: String, fromIndex: Int): Int {
    var idx = fromIndex
    while (idx < raw.length) {
        if (raw[idx] == '\n') return -1
        if (raw[idx] == '$' && raw[idx - 1] != '\\') return idx
        idx++
    }
    return -1
}

internal fun formatLightweightLatex(raw: String): String {
    var text = raw.trim()
    if (text.isEmpty()) return ""

    // 清理排版修饰符
    text = text
        .replace("\\left", "")
        .replace("\\right", "")
        .replace("\\quad", "  ")
        .replace("\\qquad", "    ")
        .replace("\\,", " ")
        .replace("\\;", " ")
        .replace("\\!", "")

    // 展开 \text{...} / \mathrm{...} / \mathbf{...}
    text = replaceSingleBraceMacro(text, "\\text") { it }
    text = replaceSingleBraceMacro(text, "\\mathrm") { it }
    text = replaceSingleBraceMacro(text, "\\mathbf") { it }
    text = replaceSingleBraceMacro(text, "\\sqrt") { "√($it)" }
    text = replaceFracMacros(text)

    // 符号替换表（禁止使用圆点分隔符）
    val replacements = listOf(
        "\\alpha" to "α",
        "\\beta" to "β",
        "\\gamma" to "γ",
        "\\delta" to "δ",
        "\\epsilon" to "ε",
        "\\theta" to "θ",
        "\\lambda" to "λ",
        "\\mu" to "μ",
        "\\pi" to "π",
        "\\sigma" to "σ",
        "\\phi" to "φ",
        "\\omega" to "ω",
        "\\Delta" to "Δ",
        "\\Sigma" to "Σ",
        "\\Omega" to "Ω",
        "\\Pi" to "Π",
        "\\times" to "×",
        "\\div" to "÷",
        "\\pm" to "±",
        "\\leq" to "≤",
        "\\le" to "≤",
        "\\geq" to "≥",
        "\\ge" to "≥",
        "\\neq" to "≠",
        "\\ne" to "≠",
        "\\approx" to "≈",
        "\\infty" to "∞",
        "\\sum" to "∑",
        "\\prod" to "∏",
        "\\int" to "∫",
        "\\partial" to "∂",
        "\\nabla" to "∇",
        "\\rightarrow" to "→",
        "\\to" to "→",
        "\\Rightarrow" to "⇒",
        "\\leftarrow" to "←",
        "\\forall" to "∀",
        "\\exists" to "∃",
        "\\notin" to "∉",
        "\\in" to "∈",
        "\\subseteq" to "⊆",
        "\\subset" to "⊂",
        "\\cup" to "∪",
        "\\cap" to "∩",
        "\\cdot" to "*",
    )
    replacements.forEach { (cmd, sym) ->
        text = text.replace(cmd, sym)
    }

    text = replaceScripts(text, '^', SUPERSCRIPT_MAP)
    text = replaceScripts(text, '_', SUBSCRIPT_MAP)
    return text.replace(Regex("[ \t]+"), " ").trim()
}

private fun replaceFracMacros(input: String): String {
    var out = input
    var searchFrom = 0
    while (true) {
        val idx = out.indexOf("\\frac", searchFrom)
        if (idx < 0) break
        val firstStart = out.indexOf('{', idx + 5)
        if (firstStart < 0) break
        val firstEnd = findMatchingBrace(out, firstStart) ?: break
        val secondStart = out.indexOf('{', firstEnd + 1)
        if (secondStart < 0) break
        val secondEnd = findMatchingBrace(out, secondStart) ?: break
        val num = out.substring(firstStart + 1, firstEnd).trim()
        val den = out.substring(secondStart + 1, secondEnd).trim()
        val replacement = "($num)/($den)"
        out = out.substring(0, idx) + replacement + out.substring(secondEnd + 1)
        searchFrom = idx + replacement.length
    }
    return out
}

private fun replaceSingleBraceMacro(
    input: String,
    macro: String,
    transform: (String) -> String,
): String {
    var out = input
    var searchFrom = 0
    while (true) {
        val idx = out.indexOf(macro, searchFrom)
        if (idx < 0) break
        val start = idx + macro.length
        if (start >= out.length || out[start] != '{') {
            searchFrom = start
            continue
        }
        val end = findMatchingBrace(out, start) ?: break
        val inner = out.substring(start + 1, end).trim()
        val replacement = transform(inner)
        out = out.substring(0, idx) + replacement + out.substring(end + 1)
        searchFrom = idx + replacement.length
    }
    return out
}

private fun findMatchingBrace(text: String, openIndex: Int): Int? {
    var depth = 0
    for (idx in openIndex until text.length) {
        when (text[idx]) {
            '{' -> depth++
            '}' -> {
                depth--
                if (depth == 0) return idx
            }
        }
    }
    return null
}

private fun replaceScripts(
    input: String,
    marker: Char,
    map: Map<Char, Char>,
): String {
    val sb = StringBuilder(input.length)
    var i = 0
    while (i < input.length) {
        if (input[i] == marker && i + 1 < input.length) {
            if (input[i + 1] == '{') {
                val end = findMatchingBrace(input, i + 1)
                if (end != null) {
                    val inner = input.substring(i + 2, end)
                    val mapped = inner.map { map[it] }
                    if (mapped.all { it != null }) {
                        mapped.forEach { sb.append(it) }
                    } else {
                        sb.append(marker).append('(').append(inner).append(')')
                    }
                    i = end + 1
                    continue
                }
            } else {
                val mapped = map[input[i + 1]]
                if (mapped != null) {
                    sb.append(mapped)
                    i += 2
                    continue
                }
            }
        }
        sb.append(input[i])
        i++
    }
    return sb.toString()
}

private val SUPERSCRIPT_MAP = mapOf(
    '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
    '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
    '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
    'n' to 'ⁿ', 'i' to 'ⁱ',
)

private val SUBSCRIPT_MAP = mapOf(
    '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
    '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
    '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
)

private fun isPotentialTableRow(line: String): Boolean {
    val trimmed = line.trim()
    return trimmed.contains('|') && trimmed.replace("|", "").isNotBlank()
}

private fun isTableSeparatorLine(line: String): Boolean {
    val trimmed = line.trim()
    if (!trimmed.contains('|') || !trimmed.contains('-')) return false
    val cells = splitTableRow(trimmed)
    return cells.isNotEmpty() && cells.all { TABLE_SEPARATOR_CELL_REGEX.matches(it.trim()) }
}

private fun splitTableRow(line: String): List<String> {
    var trimmed = line.trim()
    if (trimmed.startsWith('|')) trimmed = trimmed.drop(1)
    if (trimmed.endsWith('|')) trimmed = trimmed.dropLast(1)
    return trimmed.split('|').map { it.trim() }
}

private fun normalizeRowCells(cells: List<String>, targetSize: Int): List<String> =
    List(targetSize) { idx -> cells.getOrNull(idx).orEmpty() }

@Composable
internal fun AssistantFormattedText(
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(text) { parseAssistantMarkdownBlocks(text) }
    val brand = LocalBrand.current
    val codeBg = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val linkColor = brand.accent

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is FormattedBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }.copy(fontWeight = FontWeight.SemiBold)
                    val annotated = remember(block.text, codeBg, color, linkColor) {
                        parseInlineMarkdownAnnotated(block.text, codeBg, color, linkColor)
                    }
                    Text(
                        text = annotated,
                        style = headingStyle,
                        color = color,
                    )
                }
                is FormattedBlock.Paragraph -> {
                    val annotated = remember(block.text, codeBg, color, linkColor) {
                        parseInlineMarkdownAnnotated(block.text, codeBg, color, linkColor)
                    }
                    Text(
                        text = annotated,
                        style = style,
                        color = color,
                    )
                }
                is FormattedBlock.CodeBlock -> {
                    AssistantCodeBlockCard(
                        language = block.language,
                        code = block.code,
                    )
                }
                is FormattedBlock.MathBlock -> {
                    AssistantMathBlockCard(
                        rawLatex = block.rawLatex,
                        textColor = color,
                    )
                }
                is FormattedBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(brand.accent.copy(alpha = 0.7f)),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            block.lines.forEach { line ->
                                val annotated = remember(line, codeBg, color, linkColor) {
                                    parseInlineMarkdownAnnotated(line, codeBg, color, linkColor)
                                }
                                Text(
                                    text = annotated,
                                    style = style,
                                    color = color.copy(alpha = 0.88f),
                                )
                            }
                        }
                    }
                }
                is FormattedBlock.BulletList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEach { item ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 7.dp)
                                        .size(width = 3.dp, height = 10.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(brand.accent.copy(alpha = 0.75f)),
                                )
                                val annotated = remember(item, codeBg, color, linkColor) {
                                    parseInlineMarkdownAnnotated(item, codeBg, color, linkColor)
                                }
                                Text(
                                    text = annotated,
                                    style = style,
                                    color = color,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                is FormattedBlock.OrderedList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEach { (num, item) ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "$num.",
                                    style = style.copy(fontWeight = FontWeight.SemiBold),
                                    color = brand.accent,
                                )
                                val annotated = remember(item, codeBg, color, linkColor) {
                                    parseInlineMarkdownAnnotated(item, codeBackground = codeBg, codeColor = color, linkColor = linkColor)
                                }
                                Text(
                                    text = annotated,
                                    style = style,
                                    color = color,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                is FormattedBlock.Divider -> {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
                is FormattedBlock.Table -> {
                    AssistantMarkdownTable(
                        table = block,
                        textColor = color,
                        style = style,
                        codeBg = codeBg,
                        linkColor = linkColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantCodeBlockCard(
    language: String,
    code: String,
) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500L)
            copied = false
        }
    }
    val highlighted = remember(code, dark) { highlightCodeAnnotated(code, dark) }

    GlassSurface(
        shape = RoundedCornerShape(12.dp),
        material = GlassMaterial.CONTENT,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = language.ifBlank { "代码" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (copied) "已复制" else "复制",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalBrand.current.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            val cm = context.getSystemService(ClipboardManager::class.java)
                            cm?.setPrimaryClip(ClipData.newPlainText("iyango_code", code))
                            copied = true
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Text(
                text = highlighted,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 18.sp,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun AssistantMathBlockCard(
    rawLatex: String,
    textColor: Color,
) {
    val formatted = remember(rawLatex) { formatLightweightLatex(rawLatex) }
    GlassSurface(
        shape = RoundedCornerShape(10.dp),
        material = GlassMaterial.CONTENT,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = formatted,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
            ),
            color = textColor,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

private val CODE_TOKEN_REGEX = Regex(
    "(//[^\n]*|#[^\n]*|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|\\b(?:fun|val|var|class|object|interface|data|sealed|enum|suspend|return|if|else|when|for|while|in|is|as|import|package|def|lambda|async|await|try|except|finally|with|from|function|const|let|export|default|switch|case|break|continue|SELECT|FROM|WHERE|INSERT|UPDATE|DELETE|JOIN|ORDER|GROUP|BY|true|false|null|None|True|False)\\b|\\b\\d+(?:\\.\\d+)?\\b)",
)

private fun highlightCodeAnnotated(code: String, darkTheme: Boolean): AnnotatedString = buildAnnotatedString {
    val keywordColor = if (darkTheme) Color(0xFF93C5FD) else Color(0xFF1D4ED8)
    val stringColor = if (darkTheme) Color(0xFF86EFAC) else Color(0xFF15803D)
    val commentColor = if (darkTheme) Color(0xFF9CA3AF) else Color(0xFF6B7280)
    val numberColor = if (darkTheme) Color(0xFFFCA5A5) else Color(0xFFB45309)

    var lastIndex = 0
    for (match in CODE_TOKEN_REGEX.findAll(code)) {
        if (match.range.first > lastIndex) {
            append(code.substring(lastIndex, match.range.first))
        }
        val token = match.value
        val spanColor = when {
            token.startsWith("//") || token.startsWith("#") -> commentColor
            token.startsWith("\"") || token.startsWith("'") -> stringColor
            token.first().isDigit() -> numberColor
            else -> keywordColor
        }
        val weight = if (spanColor == keywordColor) FontWeight.SemiBold else FontWeight.Normal
        withStyle(SpanStyle(color = spanColor, fontWeight = weight)) {
            append(token)
        }
        lastIndex = match.range.last + 1
    }
    if (lastIndex < code.length) {
        append(code.substring(lastIndex))
    }
}

@Composable
private fun AssistantMarkdownTable(
    table: FormattedBlock.Table,
    textColor: Color,
    style: TextStyle,
    codeBg: Color,
    linkColor: Color,
) {
    val shape = RoundedCornerShape(10.dp)
    GlassSurface(
        shape = shape,
        material = GlassMaterial.CONTENT,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .width(IntrinsicSize.Max)
                .clip(shape),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                table.headers.forEach { header ->
                    val annotated = remember(header, codeBg, textColor, linkColor) {
                        parseInlineMarkdownAnnotated(header, codeBg, textColor, linkColor)
                    }
                    Text(
                        text = annotated,
                        style = style.copy(fontWeight = FontWeight.SemiBold),
                        color = textColor,
                        modifier = Modifier.widthIn(min = 68.dp, max = 180.dp),
                    )
                }
            }
            table.rows.forEach { row ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { cell ->
                        val annotated = remember(cell, codeBg, textColor, linkColor) {
                            parseInlineMarkdownAnnotated(cell, codeBg, textColor, linkColor)
                        }
                        Text(
                            text = annotated,
                            style = style,
                            color = textColor,
                            modifier = Modifier.widthIn(min = 68.dp, max = 180.dp),
                        )
                    }
                }
            }
        }
    }
}
