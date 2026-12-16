package com.teamtokito.tokito.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teamtokito.tokito.ui.theme.Tokito

private sealed class MdBlock {
    data class TextBlock(val lines: List<String>) : MdBlock()
    data class CodeBlock(val language: String, val code: String) : MdBlock()
}

private fun splitMarkdownBlocks(markdown: String): List<MdBlock> {
    val lines = markdown.replace("\r\n", "\n").split('\n')
    val blocks = mutableListOf<MdBlock>()
    val textBuf = mutableListOf<String>()
    val codeBuf = mutableListOf<String>()
    var inCode = false
    var codeLang = ""

    fun flushText() {
        if (textBuf.isNotEmpty()) {
            blocks += MdBlock.TextBlock(textBuf.toList())
            textBuf.clear()
        }
    }

    for (line in lines) {
        val trimmed = line.trimStart()
        if (trimmed.startsWith("```")) {
            if (!inCode) {
                flushText()
                inCode = true
                codeLang = trimmed.removePrefix("```").trim()
            } else {
                blocks += MdBlock.CodeBlock(codeLang, codeBuf.joinToString("\n"))
                codeBuf.clear()
                codeLang = ""
                inCode = false
            }
        } else if (inCode) {
            codeBuf += line
        } else {
            textBuf += line
        }
    }
    if (inCode && codeBuf.isNotEmpty()) {
        blocks += MdBlock.CodeBlock(codeLang, codeBuf.joinToString("\n"))
    }
    flushText()
    return blocks
}

private fun appendInlineMarkdown(
    builder: AnnotatedString.Builder,
    text: String,
    codeBg: Color,
    codeColor: Color
) {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    builder.withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                        appendInlineMarkdown(this, text.substring(i + 2, end), codeBg, codeColor)
                    }
                    i = end + 2
                } else {
                    builder.append("**")
                    i += 2
                }
            }
            text.startsWith("`", i) -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    builder.withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            background = codeBg,
                            color = codeColor
                        )
                    ) {
                        builder.append(" ${text.substring(i + 1, end)} ")
                    }
                    i = end + 1
                } else {
                    builder.append('`')
                    i++
                }
            }
            text.startsWith("*", i) && (i == 0 || text[i - 1] != '*') -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1 && !text.startsWith("**", i)) {
                    builder.withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        builder.append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    builder.append('*')
                    i++
                }
            }
            else -> {
                builder.append(text[i])
                i++
            }
        }
    }
}

private fun buildFormattedLines(
    lines: List<String>,
    baseColor: Color,
    accentColor: Color,
    codeBg: Color,
    quoteColor: Color
): AnnotatedString = buildAnnotatedString {
    lines.forEachIndexed { idx, raw ->
        val trimmed = raw.trim()
        when {
            trimmed.startsWith("### ") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = baseColor)) {
                    appendInlineMarkdown(this, trimmed.removePrefix("### ").trim(), codeBg, accentColor)
                }
            }
            trimmed.startsWith("## ") || trimmed.startsWith("# ") -> {
                val content = trimmed.removePrefix("## ").removePrefix("# ").trim()
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 17.sp, color = baseColor)) {
                    appendInlineMarkdown(this, content, codeBg, accentColor)
                }
            }
            trimmed.startsWith("> ") -> {
                withStyle(SpanStyle(color = quoteColor, fontStyle = FontStyle.Italic)) {
                    append("│ ")
                    appendInlineMarkdown(this, trimmed.removePrefix("> ").trim(), codeBg, accentColor)
                }
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") -> {
                val content = trimmed.drop(2).trim()
                withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold)) {
                    append("• ")
                }
                appendInlineMarkdown(this, content, codeBg, accentColor)
            }
            Regex("^\\d+\\.\\s+.*").matches(trimmed) -> {
                val dotIdx = trimmed.indexOf('.')
                val numPrefix = trimmed.substring(0, dotIdx + 1)
                val body = trimmed.substring(dotIdx + 1).trimStart()
                withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.SemiBold)) {
                    append("$numPrefix ")
                }
                appendInlineMarkdown(this, body, codeBg, accentColor)
            }
            else -> appendInlineMarkdown(this, raw, codeBg, accentColor)
        }
        if (idx < lines.lastIndex) append('\n')
    }
}

/**
 * Renders structured chatbot markdown: headings, bold/italic, inline code,
 * bullet & numbered lists, blockquotes, and fenced code blocks with one-tap copy.
 */
@Composable
fun MarkdownMessageText(
    text: String,
    textColor: Color,
    style: TextStyle,
    onCopyCode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = Tokito.colors
    val blocks = remember(text) { splitMarkdownBlocks(text) }
    val codeBg = colors.fill
    val codeColor = colors.accentText
    val quoteColor = colors.textMid

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (blocks.isEmpty() && text.isNotBlank()) {
            Text(
                text = text,
                color = textColor,
                style = style
            )
        }
        blocks.forEach { block ->
            when (block) {
                is MdBlock.TextBlock -> {
                    val annotated = remember(block.lines, textColor, codeBg, codeColor) {
                        buildFormattedLines(block.lines, textColor, codeColor, codeBg, quoteColor)
                    }
                    Text(
                        text = annotated,
                        color = textColor,
                        style = style
                    )
                }
                is MdBlock.CodeBlock -> {
                    val shape = RoundedCornerShape(14.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(if (colors.isDark) Color(0xFF0A0F1A) else colors.surfaceRaised)
                            .border(0.75.dp, colors.cardBorder, shape)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.fill)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = block.language.ifBlank { "code" }.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = colors.textMid
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onCopyCode(block.code) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = AppleSymbols.Copy,
                                    contentDescription = "Copy code",
                                    tint = colors.accentText,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Copy",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accentText
                                )
                            }
                        }
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 19.sp
                            ),
                            color = colors.textHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}
