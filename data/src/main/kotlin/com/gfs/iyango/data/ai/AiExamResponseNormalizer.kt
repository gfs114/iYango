package com.gfs.iyango.data.ai

import com.gfs.iyango.core.domain.AiExamImportParseResult
import com.gfs.iyango.core.domain.AiParsedExamItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 将大模型返回的自由文本/JSON 规整为结构化考试与作业事项列表（纯 JVM 可单测）。
 */
internal object AiExamResponseNormalizer {

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun normalize(rawContent: String): AiExamImportParseResult {
        val cleaned = extractJsonPayload(rawContent)
            ?: return AiExamImportParseResult.Failed("未在模型返回内容中找到可解析的 JSON")

        val root = runCatching { lenientJson.parseToJsonElement(cleaned) }.getOrNull()
            ?: return AiExamImportParseResult.Failed("模型返回 JSON 格式异常，请重试")

        val warnings = mutableListOf<String>()
        val rawArray: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> {
                (root["warnings"] as? JsonArray)?.forEach { el ->
                    (el as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let(warnings::add)
                }
                (root["items"] as? JsonArray)
                    ?: (root["exams"] as? JsonArray)
                    ?: (root["tasks"] as? JsonArray)
                    ?: return AiExamImportParseResult.Failed("未识别到任何考试或作业条目")
            }
            else -> return AiExamImportParseResult.Failed("未识别到任何考试或作业条目")
        }

        val parsed = rawArray.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val subject = obj.firstString("subject", "title", "name", "course")
            if (subject.isBlank()) return@mapNotNull null
            val rawType = obj.firstString("type", "category", "kind")
            val normalizedType = normalizeCategory(rawType, subject)
            val date = normalizeDate(obj.firstString("date", "dueDate", "deadline", "startDate"))
            val endDate = normalizeDate(obj.firstString("endDate"))
            val startTime = normalizeTime(obj.firstString("startTime", "time", "dueTime"))
            val endTime = normalizeTime(obj.firstString("endTime"))
            val location = obj.firstString("location", "classroom", "room", "place")
            val seat = obj.firstString("seat", "seatNumber")
            val note = obj.firstString("note", "remark", "description")
            AiParsedExamItem(
                subject = subject,
                type = normalizedType,
                date = date,
                endDate = endDate,
                startTime = startTime,
                endTime = endTime,
                location = location,
                seat = seat,
                note = note,
            )
        }

        if (parsed.isEmpty()) {
            return AiExamImportParseResult.Failed("未提取到有效的考试或作业名称，请补充更清晰的图片或文字")
        }

        return AiExamImportParseResult.Ready(
            items = parsed,
            summary = "已识别 ${parsed.size} 项考试与作业",
            warnings = warnings,
        )
    }

    private fun extractJsonPayload(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val fenced = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
            .find(trimmed)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
        val candidate = if (!fenced.isNullOrEmpty()) fenced else trimmed
        val objStart = candidate.indexOf('{')
        val arrStart = candidate.indexOf('[')
        val start = when {
            objStart >= 0 && arrStart >= 0 -> minOf(objStart, arrStart)
            objStart >= 0 -> objStart
            arrStart >= 0 -> arrStart
            else -> return null
        }
        val expectedEnd = if (candidate[start] == '{') '}' else ']'
        val end = candidate.lastIndexOf(expectedEnd)
        if (end <= start) return null
        return candidate.substring(start, end + 1)
    }

    private fun JsonObject.firstString(vararg keys: String): String {
        for (k in keys) {
            val v: JsonElement = this[k] ?: continue
            val text = (v as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (text.isNotEmpty() && text != "null") return text
        }
        return ""
    }

    private fun normalizeCategory(raw: String, subject: String): String {
        val merged = "$raw $subject"
        return when {
            raw.contains("实验") || subject.contains("实验") -> "实验"
            raw.contains("作业") || raw.contains("论文") || raw.contains("报告") || raw.contains("DDL", ignoreCase = true) ||
                subject.contains("作业") || subject.contains("DDL", ignoreCase = true) -> "作业"
            raw.contains("报名") -> "报名截止"
            raw.contains("考级") || raw.contains("四六级") -> "考级"
            raw.contains("答辩") -> "答辩"
            raw.contains("倒数") || raw.contains("放假") -> "倒数日"
            raw.isNotBlank() -> raw.take(12)
            else -> "考试"
        }
    }

    private fun normalizeDate(raw: String): String {
        val clean = raw.trim().replace('/', '-').replace('.', '-')
        if (clean.isEmpty()) return ""
        val match = Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})").find(clean) ?: return ""
        val year = match.groupValues[1].toIntOrNull() ?: return ""
        val month = match.groupValues[2].toIntOrNull()?.takeIf { it in 1..12 } ?: return ""
        val day = match.groupValues[3].toIntOrNull()?.takeIf { it in 1..31 } ?: return ""
        return "%04d-%02d-%02d".format(year, month, day)
    }

    private fun normalizeTime(raw: String): String {
        val clean = raw.trim().replace('：', ':')
        if (clean.isEmpty()) return ""
        val match = Regex("(\\d{1,2}):(\\d{2})").find(clean) ?: return ""
        val hour = match.groupValues[1].toIntOrNull()?.takeIf { it in 0..23 } ?: return ""
        val minute = match.groupValues[2].toIntOrNull()?.takeIf { it in 0..59 } ?: return ""
        return "%02d:%02d".format(hour, minute)
    }
}
