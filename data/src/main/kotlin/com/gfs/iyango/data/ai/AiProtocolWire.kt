package com.gfs.iyango.data.ai

import com.gfs.iyango.core.domain.AiApiProtocol
import com.gfs.iyango.core.domain.AiChatMessage
import com.gfs.iyango.core.domain.AiChatRole
import com.gfs.iyango.core.domain.AiChatTurnResult
import com.gfs.iyango.core.domain.AiImagePayload
import com.gfs.iyango.core.domain.AiProviderCapabilities
import com.gfs.iyango.core.domain.AiProviderConfig
import com.gfs.iyango.core.domain.AiSourceCitation
import com.gfs.iyango.core.domain.AiTokenUsage
import com.gfs.iyango.core.domain.AiToolCall
import com.gfs.iyango.core.domain.AiToolDefinition
import com.gfs.iyango.core.domain.AiTurnRequestOptions
import java.net.URI
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal const val ANTHROPIC_API_VERSION = "2023-06-01"
private const val ANTHROPIC_DEFAULT_MAX_TOKENS = 4096

private val WIRE_JSON = Json { ignoreUnknownKeys = true }

private val KNOWN_ENDPOINT_SUFFIXES = listOf(
    "/chat/completions",
    "/responses",
    "/messages",
    "/models",
)

internal fun resolveEndpointUrl(
    rawBaseUrl: String,
    protocol: AiApiProtocol,
): Result<String> {
    val (trimmed, uri) = validateOpenAiBaseUrl(rawBaseUrl).getOrElse { return Result.failure(it) }
    return when (protocol) {
        AiApiProtocol.OPENAI_CHAT -> {
            val clean = stripKnownSuffixes(trimmed, uri, keepSuffix = "/chat/completions")
            if (clean.endsWith("/chat/completions", ignoreCase = true)) {
                Result.success(clean)
            } else {
                Result.success("$clean/chat/completions")
            }
        }
        AiApiProtocol.OPENAI_RESPONSES -> {
            val clean = stripKnownSuffixes(trimmed, uri, keepSuffix = "/responses")
            if (clean.endsWith("/responses", ignoreCase = true)) {
                Result.success(clean)
            } else {
                Result.success("$clean/responses")
            }
        }
        AiApiProtocol.ANTHROPIC_MESSAGES -> {
            val clean = stripKnownSuffixes(trimmed, uri, keepSuffix = "/messages")
            if (clean.endsWith("/messages", ignoreCase = true)) {
                Result.success(clean)
            } else {
                val strippedUriPath = runCatching { URI(clean).path }.getOrNull()?.trimEnd('/').orEmpty()
                if (strippedUriPath.isEmpty()) {
                    Result.success("$clean/v1/messages")
                } else {
                    Result.success("$clean/messages")
                }
            }
        }
    }
}

internal fun resolveModelsUrl(
    rawBaseUrl: String,
    protocol: AiApiProtocol,
): Result<String> {
    val (trimmed, uri) = validateOpenAiBaseUrl(rawBaseUrl).getOrElse { return Result.failure(it) }
    val clean = stripKnownSuffixes(trimmed, uri, keepSuffix = "/models")
    if (clean.endsWith("/models", ignoreCase = true)) {
        return Result.success(clean)
    }
    val strippedUriPath = runCatching { URI(clean).path }.getOrNull()?.trimEnd('/').orEmpty()
    val resolved = if (protocol == AiApiProtocol.ANTHROPIC_MESSAGES && strippedUriPath.isEmpty()) {
        "$clean/v1/models"
    } else {
        "$clean/models"
    }
    return Result.success(resolved)
}

internal fun resolveOpenAiSpeechUrl(
    rawBaseUrl: String,
    suffix: String,
): Result<String> {
    val (trimmed, uri) = validateOpenAiBaseUrl(rawBaseUrl).getOrElse { return Result.failure(it) }
    val clean = stripKnownSuffixes(trimmed, uri, keepSuffix = suffix)
    return if (clean.endsWith(suffix, ignoreCase = true)) {
        Result.success(clean)
    } else {
        Result.success("$clean$suffix")
    }
}

internal fun endpointPreviewPath(
    rawBaseUrl: String,
    protocol: AiApiProtocol,
): String {
    val fallback = when (protocol) {
        AiApiProtocol.OPENAI_CHAT -> "POST /v1/chat/completions"
        AiApiProtocol.OPENAI_RESPONSES -> "POST /v1/responses"
        AiApiProtocol.ANTHROPIC_MESSAGES -> "POST /v1/messages"
    }
    val url = resolveEndpointUrl(rawBaseUrl, protocol).getOrNull() ?: return fallback
    val path = runCatching { URI(url).path }.getOrNull()?.takeIf { it.isNotBlank() } ?: return fallback
    return "POST $path"
}

internal fun buildAuthHeaders(
    protocol: AiApiProtocol,
    apiKey: String,
): Map<String, String> = when (protocol) {
    AiApiProtocol.OPENAI_CHAT,
    AiApiProtocol.OPENAI_RESPONSES,
    -> mapOf(
        "Authorization" to "Bearer $apiKey",
        "Accept" to "application/json",
    )
    AiApiProtocol.ANTHROPIC_MESSAGES -> mapOf(
        "x-api-key" to apiKey,
        "anthropic-version" to ANTHROPIC_API_VERSION,
        "Accept" to "application/json",
    )
}

internal fun buildConnectionTestRequestJson(
    protocol: AiApiProtocol,
    model: String,
): String = when (protocol) {
    AiApiProtocol.OPENAI_CHAT -> buildJsonObject {
        put("model", model)
        put("max_tokens", 16)
        put("temperature", 0)
        putJsonArray("messages") {
            addJsonObject {
                put("role", "user")
                put("content", "Reply OK")
            }
        }
    }.toString()

    AiApiProtocol.OPENAI_RESPONSES -> buildJsonObject {
        put("model", model)
        put("max_output_tokens", 16)
        put("input", "Reply OK")
    }.toString()

    AiApiProtocol.ANTHROPIC_MESSAGES -> buildJsonObject {
        put("model", model)
        put("max_tokens", 16)
        putJsonArray("messages") {
            addJsonObject {
                put("role", "user")
                put("content", "Reply OK")
            }
        }
    }.toString()
}

internal fun buildScheduleImportRequestJson(
    protocol: AiApiProtocol,
    model: String,
    systemPrompt: String,
    userPromptText: String,
    images: List<AiImagePayload>,
): String = when (protocol) {
    AiApiProtocol.OPENAI_CHAT -> buildJsonObject {
        put("model", model)
        put("temperature", 0.1)
        putJsonObject("response_format") {
            put("type", "json_object")
        }
        putJsonArray("messages") {
            addJsonObject {
                put("role", "system")
                put("content", systemPrompt)
            }
            addJsonObject {
                put("role", "user")
                if (images.isEmpty()) {
                    put("content", userPromptText)
                } else {
                    putJsonArray("content") {
                        addJsonObject {
                            put("type", "text")
                            put("text", userPromptText)
                        }
                        images.forEach { image ->
                            val b64 = Base64.getEncoder().encodeToString(image.bytes)
                            val mime = image.mimeType.ifBlank { "image/jpeg" }
                            addJsonObject {
                                put("type", "image_url")
                                putJsonObject("image_url") {
                                    put("url", "data:$mime;base64,$b64")
                                }
                            }
                        }
                    }
                }
            }
        }
    }.toString()

    AiApiProtocol.OPENAI_RESPONSES -> buildJsonObject {
        put("model", model)
        put("instructions", systemPrompt)
        put("temperature", 0.1)
        putJsonArray("input") {
            addJsonObject {
                put("role", "user")
                putJsonArray("content") {
                    addJsonObject {
                        put("type", "input_text")
                        put("text", userPromptText)
                    }
                    images.forEach { image ->
                        val b64 = Base64.getEncoder().encodeToString(image.bytes)
                        val mime = image.mimeType.ifBlank { "image/jpeg" }
                        addJsonObject {
                            put("type", "input_image")
                            put("image_url", "data:$mime;base64,$b64")
                        }
                    }
                }
            }
        }
    }.toString()

    AiApiProtocol.ANTHROPIC_MESSAGES -> buildJsonObject {
        put("model", model)
        put("max_tokens", ANTHROPIC_DEFAULT_MAX_TOKENS)
        put("temperature", 0.1)
        put("system", systemPrompt)
        putJsonArray("messages") {
            addJsonObject {
                put("role", "user")
                if (images.isEmpty()) {
                    put("content", userPromptText)
                } else {
                    putJsonArray("content") {
                        images.forEach { image ->
                            val b64 = Base64.getEncoder().encodeToString(image.bytes)
                            val mime = image.mimeType.ifBlank { "image/jpeg" }
                            addJsonObject {
                                put("type", "image")
                                putJsonObject("source") {
                                    put("type", "base64")
                                    put("media_type", mime)
                                    put("data", b64)
                                }
                            }
                        }
                        addJsonObject {
                            put("type", "text")
                            put("text", userPromptText)
                        }
                    }
                }
            }
        }
    }.toString()
}

internal fun buildChatTurnRequestJson(
    protocol: AiApiProtocol,
    model: String,
    systemPrompt: String,
    messages: List<AiChatMessage>,
    tools: List<AiToolDefinition>,
    stream: Boolean = false,
    config: AiProviderConfig? = null,
    options: AiTurnRequestOptions = AiTurnRequestOptions(),
): String {
    val cap = config?.let { AiProviderCapabilities.from(it) } ?: AiProviderCapabilities.NONE
    val thinkingEnabled = cap.isDeepSeek && (config?.thinkingEnabled == true)
    val includeWebTools = cap.supportsWebSearch && (config?.webSearchEnabled == true) && options.enableWebSearch

    return when (protocol) {
        AiApiProtocol.OPENAI_CHAT -> buildJsonObject {
            put("model", model)
            if (cap.isDeepSeek) {
                putJsonObject("thinking") {
                    put("type", if (thinkingEnabled) "enabled" else "disabled")
                }
                if (thinkingEnabled) {
                    put("reasoning_effort", config!!.reasoningEffort.wireValue)
                } else {
                    put("temperature", 0.2)
                }
                if (options.requestTitle && cap.supportsTitle) {
                    putJsonObject("title") { put("enabled", true) }
                }
                if (config?.safetyCheckEnabled == true) {
                    putJsonObject("safety_check") { put("level", "high") }
                }
            } else {
                put("temperature", 0.2)
            }
            if (stream) {
                put("stream", true)
                if (cap.isDeepSeek) {
                    putJsonObject("stream_options") { put("include_usage", true) }
                }
            }
            putJsonArray("messages") {
                if (systemPrompt.isNotBlank()) {
                    addJsonObject {
                        put("role", "system")
                        put("content", systemPrompt)
                    }
                }
                messages.forEach { msg ->
                    when (msg.role) {
                        AiChatRole.USER -> {
                            if (cap.supportsLatestReminder && msg.latestReminder.isNotBlank()) {
                                addJsonObject {
                                    put("role", "latest_reminder")
                                    put("content", msg.latestReminder)
                                }
                            }
                            addJsonObject {
                                put("role", "user")
                                val uploadedFiles = msg.files.filter { it.uploadedFileId.isNotBlank() }
                                if (msg.images.isEmpty() && uploadedFiles.isEmpty()) {
                                    put("content", msg.content)
                                } else {
                                    putJsonArray("content") {
                                        if (msg.content.isNotBlank()) {
                                            addJsonObject {
                                                put("type", "text")
                                                put("text", msg.content)
                                            }
                                        }
                                        msg.images.forEach { image ->
                                            val b64 = Base64.getEncoder().encodeToString(image.bytes)
                                            val mime = image.mimeType.ifBlank { "image/jpeg" }
                                            addJsonObject {
                                                put("type", "image_url")
                                                putJsonObject("image_url") {
                                                    put("url", "data:$mime;base64,$b64")
                                                    if (cap.isDeepSeek) {
                                                        put("detail", "high")
                                                    }
                                                }
                                            }
                                        }
                                        uploadedFiles.forEach { file ->
                                            addJsonObject {
                                                put("type", "file")
                                                put("file_id", file.uploadedFileId)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        AiChatRole.ASSISTANT -> addJsonObject {
                            put("role", "assistant")
                            if (msg.content.isNotEmpty()) {
                                put("content", msg.content)
                            } else if (msg.toolCalls.isNotEmpty()) {
                                put("content", "")
                            }
                            if (msg.reasoning.isNotEmpty() || (thinkingEnabled && tools.isNotEmpty())) {
                                put("reasoning_content", msg.reasoning)
                            }
                            if (msg.toolCalls.isNotEmpty()) {
                                putJsonArray("tool_calls") {
                                    msg.toolCalls.forEach { call ->
                                        addJsonObject {
                                            put("id", call.id)
                                            put("type", "function")
                                            putJsonObject("function") {
                                                put("name", call.name)
                                                put("arguments", call.argumentsJson.ifBlank { "{}" })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        AiChatRole.TOOL -> addJsonObject {
                            put("role", "tool")
                            put("tool_call_id", msg.toolCallId)
                            put("content", msg.content)
                        }
                    }
                }
            }
            if (tools.isNotEmpty() || includeWebTools) {
                putJsonArray("tools") {
                    tools.forEach { tool ->
                        val rawSchema = parseSchemaJsonObject(tool.parametersSchemaJson)
                        val schema = if (cap.isDeepSeekBeta) normalizeStrictSchema(rawSchema) else rawSchema
                        addJsonObject {
                            put("type", "function")
                            putJsonObject("function") {
                                put("name", tool.name)
                                if (cap.isDeepSeekBeta) put("strict", true)
                                put("description", tool.description)
                                put("parameters", schema)
                            }
                        }
                    }
                    if (includeWebTools) {
                        addJsonObject { put("type", "deepseek_web_search") }
                        addJsonObject { put("type", "deepseek_read_url") }
                    }
                }
            }
        }.toString()

        AiApiProtocol.OPENAI_RESPONSES -> buildJsonObject {
            put("model", model)
            if (cap.isDeepSeek) {
                putJsonObject("reasoning") {
                    put("effort", if (thinkingEnabled) config!!.reasoningEffort.wireValue else "none")
                }
                if (!thinkingEnabled) {
                    put("temperature", 0.2)
                }
                if (options.requestTitle && cap.supportsTitle) {
                    putJsonObject("title") { put("enabled", true) }
                }
                if (config?.safetyCheckEnabled == true) {
                    putJsonObject("safety_check") { put("level", "high") }
                }
            } else {
                put("temperature", 0.2)
            }
            if (stream) put("stream", true)
            if (systemPrompt.isNotBlank()) {
                put("instructions", systemPrompt)
            }
            putJsonArray("input") {
                messages.forEach { msg ->
                    when (msg.role) {
                        AiChatRole.USER -> addJsonObject {
                            put("role", "user")
                            val uploadedFiles = msg.files.filter { it.uploadedFileId.isNotBlank() }
                            if (msg.images.isEmpty() && uploadedFiles.isEmpty()) {
                                put("content", msg.content)
                            } else {
                                putJsonArray("content") {
                                    if (msg.content.isNotBlank()) {
                                        addJsonObject {
                                            put("type", "input_text")
                                            put("text", msg.content)
                                        }
                                    }
                                    msg.images.forEach { image ->
                                        val b64 = Base64.getEncoder().encodeToString(image.bytes)
                                        val mime = image.mimeType.ifBlank { "image/jpeg" }
                                        addJsonObject {
                                            put("type", "input_image")
                                            put("image_url", "data:$mime;base64,$b64")
                                        }
                                    }
                                    uploadedFiles.forEach { file ->
                                        addJsonObject {
                                            put("type", "input_file")
                                            put("file_id", file.uploadedFileId)
                                        }
                                    }
                                }
                            }
                        }
                        AiChatRole.ASSISTANT -> {
                            if (msg.content.isNotEmpty()) {
                                addJsonObject {
                                    put("role", "assistant")
                                    put("content", msg.content)
                                }
                            }
                            msg.toolCalls.forEach { call ->
                                addJsonObject {
                                    put("type", "function_call")
                                    put("call_id", call.id)
                                    put("name", call.name)
                                    put("arguments", call.argumentsJson.ifBlank { "{}" })
                                }
                            }
                        }
                        AiChatRole.TOOL -> addJsonObject {
                            put("type", "function_call_output")
                            put("call_id", msg.toolCallId)
                            put("output", msg.content)
                        }
                    }
                }
            }
            if (tools.isNotEmpty() || includeWebTools) {
                putJsonArray("tools") {
                    tools.forEach { tool ->
                        val rawSchema = parseSchemaJsonObject(tool.parametersSchemaJson)
                        val schema = if (cap.isDeepSeekBeta) normalizeStrictSchema(rawSchema) else rawSchema
                        addJsonObject {
                            put("type", "function")
                            put("name", tool.name)
                            if (cap.isDeepSeekBeta) put("strict", true)
                            put("description", tool.description)
                            put("parameters", schema)
                        }
                    }
                    if (includeWebTools) {
                        addJsonObject { put("type", "deepseek_web_search") }
                        addJsonObject { put("type", "deepseek_read_url") }
                    }
                }
            }
        }.toString()

        AiApiProtocol.ANTHROPIC_MESSAGES -> buildJsonObject {
            put("model", model)
            put("max_tokens", ANTHROPIC_DEFAULT_MAX_TOKENS)
            if (cap.isDeepSeek) {
                putJsonObject("thinking") {
                    put("type", if (thinkingEnabled) "enabled" else "disabled")
                }
                if (thinkingEnabled) {
                    putJsonObject("output_config") {
                        put("effort", config!!.reasoningEffort.wireValue)
                    }
                } else {
                    put("temperature", 0.2)
                }
                if (options.requestTitle && cap.supportsTitle) {
                    putJsonObject("title") { put("enabled", true) }
                }
                if (config?.safetyCheckEnabled == true) {
                    putJsonObject("safety_check") { put("level", "high") }
                }
            } else {
                put("temperature", 0.2)
            }
            if (stream) put("stream", true)
            if (systemPrompt.isNotBlank()) {
                put("system", systemPrompt)
            }
            putJsonArray("messages") {
                var idx = 0
                while (idx < messages.size) {
                    val msg = messages[idx]
                    when (msg.role) {
                        AiChatRole.USER -> {
                            if (cap.supportsLatestReminder && msg.latestReminder.isNotBlank()) {
                                addJsonObject {
                                    put("role", "latest_reminder")
                                    put("content", msg.latestReminder)
                                }
                            }
                            addJsonObject {
                                put("role", "user")
                                val uploadedFiles = msg.files.filter { it.uploadedFileId.isNotBlank() }
                                if (msg.images.isEmpty() && uploadedFiles.isEmpty()) {
                                    put("content", msg.content)
                                } else {
                                    putJsonArray("content") {
                                        msg.images.forEach { image ->
                                            val b64 = Base64.getEncoder().encodeToString(image.bytes)
                                            val mime = image.mimeType.ifBlank { "image/jpeg" }
                                            addJsonObject {
                                                put("type", "image")
                                                putJsonObject("source") {
                                                    put("type", "base64")
                                                    put("media_type", mime)
                                                    put("data", b64)
                                                }
                                            }
                                        }
                                        uploadedFiles.forEach { file ->
                                            addJsonObject {
                                                put("type", "document")
                                                putJsonObject("source") {
                                                    put("type", "file")
                                                    put("file_id", file.uploadedFileId)
                                                }
                                            }
                                        }
                                        if (msg.content.isNotBlank()) {
                                            addJsonObject {
                                                put("type", "text")
                                                put("text", msg.content)
                                            }
                                        }
                                    }
                                }
                            }
                            idx++
                        }
                        AiChatRole.ASSISTANT -> {
                            addJsonObject {
                                put("role", "assistant")
                                if (msg.toolCalls.isEmpty() && msg.reasoning.isEmpty()) {
                                    put("content", msg.content)
                                } else {
                                    putJsonArray("content") {
                                        if (msg.reasoning.isNotEmpty()) {
                                            addJsonObject {
                                                put("type", "thinking")
                                                put("thinking", msg.reasoning)
                                                if (msg.reasoningSignature.isNotBlank()) {
                                                    put("signature", msg.reasoningSignature)
                                                }
                                            }
                                        }
                                        if (msg.content.isNotBlank()) {
                                            addJsonObject {
                                                put("type", "text")
                                                put("text", msg.content)
                                            }
                                        }
                                        msg.toolCalls.forEach { call ->
                                            addJsonObject {
                                                put("type", "tool_use")
                                                put("id", call.id)
                                                put("name", call.name)
                                                put("input", parseJsonObjectOrEmpty(call.argumentsJson))
                                            }
                                        }
                                    }
                                }
                            }
                            idx++
                        }
                        AiChatRole.TOOL -> {
                            // Coalesce consecutive tool results into one user turn as required by Anthropic API.
                            val groupedToolResults = mutableListOf<AiChatMessage>()
                            while (idx < messages.size && messages[idx].role == AiChatRole.TOOL) {
                                groupedToolResults += messages[idx]
                                idx++
                            }
                            addJsonObject {
                                put("role", "user")
                                putJsonArray("content") {
                                    groupedToolResults.forEach { toolMsg ->
                                        addJsonObject {
                                            put("type", "tool_result")
                                            put("tool_use_id", toolMsg.toolCallId)
                                            put("content", toolMsg.content)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (tools.isNotEmpty() || includeWebTools) {
                putJsonArray("tools") {
                    tools.forEach { tool ->
                        val rawSchema = parseSchemaJsonObject(tool.parametersSchemaJson)
                        val schema = if (cap.isDeepSeekBeta) normalizeStrictSchema(rawSchema) else rawSchema
                        addJsonObject {
                            put("name", tool.name)
                            if (cap.isDeepSeekBeta) put("strict", true)
                            put("description", tool.description)
                            put("input_schema", schema)
                        }
                    }
                    if (includeWebTools) {
                        addJsonObject {
                            put("type", "deepseek_web_search")
                            put("name", "deepseek_web_search")
                        }
                        addJsonObject {
                            put("type", "deepseek_read_url")
                            put("name", "deepseek_read_url")
                        }
                    }
                }
            }
        }.toString()
    }
}

internal fun parseChatTurnResponse(
    protocol: AiApiProtocol,
    responseBody: String,
): AiChatTurnResult.Reply? {
    val root = runCatching { WIRE_JSON.parseToJsonElement(responseBody) as? JsonObject }.getOrNull()
        ?: return null
    return when (protocol) {
        AiApiProtocol.OPENAI_CHAT -> parseOpenAiChatResponse(root)
        AiApiProtocol.OPENAI_RESPONSES -> parseOpenAiResponsesResponse(root)
        AiApiProtocol.ANTHROPIC_MESSAGES -> parseAnthropicMessagesResponse(root)
    }
}

internal fun extractAssistantText(
    protocol: AiApiProtocol,
    responseBody: String,
): String? = parseChatTurnResponse(protocol, responseBody)?.text?.takeIf { it.isNotBlank() }

private fun parseOpenAiChatResponse(root: JsonObject): AiChatTurnResult.Reply? {
    val choices = root["choices"] as? JsonArray ?: return null
    val first = choices.firstOrNull() as? JsonObject ?: return null
    val message = first["message"] as? JsonObject ?: return null
    val text = when (val content = message["content"]) {
        is JsonPrimitive -> content.takeIf { it.isString }?.content.orEmpty()
        is JsonArray -> content.mapNotNull { part ->
            val partObj = part as? JsonObject ?: return@mapNotNull null
            partObj.stringOrNull("text")
        }.joinToString("\n")
        else -> ""
    }
    val reasoning = message.stringOrNull("reasoning_content").orEmpty()
    val title = message.stringOrNull("title")
        ?: root.stringOrNull("title")
        ?: ""
    val siteLookup = collectServerToolSiteLookup(message["server_tool_calls"] as? JsonArray)
    val sources = extractSourcesFromAnnotations(message["annotations"] as? JsonArray, siteLookup)
    val usage = parseUsageObject(root["usage"] as? JsonObject)

    val toolCalls = (message["tool_calls"] as? JsonArray)?.mapIndexedNotNull { index, item ->
        val obj = item as? JsonObject ?: return@mapIndexedNotNull null
        val fn = obj["function"] as? JsonObject ?: return@mapIndexedNotNull null
        val name = fn.stringOrNull("name")?.trim().orEmpty()
        if (name.isEmpty()) return@mapIndexedNotNull null
        val id = obj.stringOrNull("id")?.trim()?.takeIf { it.isNotEmpty() } ?: "call_${index + 1}"
        val rawArgs = fn["arguments"]
        val argsJson = when (rawArgs) {
            is JsonPrimitive -> if (rawArgs.isString) rawArgs.content else rawArgs.toString()
            is JsonObject -> rawArgs.toString()
            else -> "{}"
        }
        AiToolCall(id = id, name = name, argumentsJson = argsJson)
    }.orEmpty()
    if (text.isBlank() && toolCalls.isEmpty()) return null
    return AiChatTurnResult.Reply(
        text = text,
        toolCalls = toolCalls,
        reasoning = reasoning,
        title = title,
        sources = sources,
        usage = usage,
    )
}

private fun parseOpenAiResponsesResponse(root: JsonObject): AiChatTurnResult.Reply? {
    val output = root["output"] as? JsonArray
    val textParts = mutableListOf<String>()
    val reasoningParts = mutableListOf<String>()
    val toolCalls = mutableListOf<AiToolCall>()
    val sources = linkedMapOf<String, AiSourceCitation>()

    output?.forEachIndexed { index, item ->
        val obj = item as? JsonObject ?: return@forEachIndexed
        when (obj.stringOrNull("type").orEmpty()) {
            "function_call" -> {
                val name = obj.stringOrNull("name")?.trim().orEmpty()
                if (name.isNotEmpty()) {
                    val callId = obj.stringOrNull("call_id")?.trim()?.takeIf { it.isNotEmpty() }
                        ?: obj.stringOrNull("id")?.trim()?.takeIf { it.isNotEmpty() }
                        ?: "call_${index + 1}"
                    val args = when (val rawArgs = obj["arguments"]) {
                        is JsonPrimitive -> if (rawArgs.isString) rawArgs.content else rawArgs.toString()
                        is JsonObject -> rawArgs.toString()
                        else -> "{}"
                    }
                    toolCalls += AiToolCall(id = callId, name = name, argumentsJson = args)
                }
            }
            "reasoning" -> {
                val summary = obj["summary"] as? JsonArray
                summary?.forEach { part ->
                    val partObj = part as? JsonObject ?: return@forEach
                    val value = partObj.stringOrNull("text")
                    if (!value.isNullOrBlank()) reasoningParts += value
                }
                val content = obj["content"] as? JsonArray
                content?.forEach { part ->
                    val partObj = part as? JsonObject ?: return@forEach
                    val value = partObj.stringOrNull("text")
                    if (!value.isNullOrBlank()) reasoningParts += value
                }
            }
            "message" -> {
                val content = obj["content"] as? JsonArray
                content?.forEach { part ->
                    val partObj = part as? JsonObject ?: return@forEach
                    val partType = partObj.stringOrNull("type").orEmpty()
                    if (partType == "output_text" || partType == "text") {
                        val value = partObj.stringOrNull("text")
                        if (!value.isNullOrBlank()) {
                            textParts += value
                        }
                        extractSourcesFromAnnotations(partObj["annotations"] as? JsonArray, emptyMap())
                            .forEach { sources.putIfAbsent(it.url, it) }
                    }
                }
            }
        }
    }

    if (textParts.isEmpty()) {
        val topOutputText = root.stringOrNull("output_text")
        if (!topOutputText.isNullOrBlank()) {
            textParts += topOutputText
        }
    }
    val text = textParts.joinToString("\n")
    if (text.isBlank() && toolCalls.isEmpty()) return null
    return AiChatTurnResult.Reply(
        text = text,
        toolCalls = toolCalls,
        reasoning = reasoningParts.joinToString("\n"),
        title = root.stringOrNull("title").orEmpty(),
        sources = sources.values.toList(),
        usage = parseUsageObject(root["usage"] as? JsonObject),
    )
}

private fun parseAnthropicMessagesResponse(root: JsonObject): AiChatTurnResult.Reply? {
    val content = root["content"] as? JsonArray ?: return null
    val textParts = mutableListOf<String>()
    val reasoningParts = mutableListOf<String>()
    var reasoningSignature = ""
    val toolCalls = mutableListOf<AiToolCall>()
    val sources = linkedMapOf<String, AiSourceCitation>()
    val siteLookup = linkedMapOf<String, String>()

    content.forEach { item ->
        val obj = item as? JsonObject ?: return@forEach
        if (obj.stringOrNull("type") == "web_search_tool_result") {
            (obj["content"] as? JsonArray)?.forEach { r ->
                val rObj = r as? JsonObject ?: return@forEach
                val url = rObj.stringOrNull("url")?.trim().orEmpty()
                val site = rObj.stringOrNull("site_name")?.trim().orEmpty()
                if (url.isNotEmpty() && site.isNotEmpty()) {
                    siteLookup[url] = site
                }
            }
        }
    }

    content.forEachIndexed { index, item ->
        val obj = item as? JsonObject ?: return@forEachIndexed
        when (obj.stringOrNull("type").orEmpty()) {
            "thinking" -> {
                val thinking = obj.stringOrNull("thinking")
                if (!thinking.isNullOrEmpty()) reasoningParts += thinking
                val sig = obj.stringOrNull("signature")
                if (!sig.isNullOrBlank()) reasoningSignature = sig
            }
            "text" -> {
                val value = obj.stringOrNull("text")
                if (!value.isNullOrBlank()) {
                    textParts += value
                }
                (obj["citations"] as? JsonArray)?.forEach { c ->
                    val cObj = c as? JsonObject ?: return@forEach
                    val url = cObj.stringOrNull("url")?.trim().orEmpty()
                    if (url.isNotEmpty()) {
                        val title = cObj.stringOrNull("title")?.trim().orEmpty().ifEmpty { url }
                        sources.putIfAbsent(
                            url,
                            AiSourceCitation(
                                title = title,
                                url = url,
                                siteName = siteLookup[url].orEmpty(),
                            ),
                        )
                    }
                }
            }
            "tool_use" -> {
                val name = obj.stringOrNull("name")?.trim().orEmpty()
                if (name.isNotEmpty()) {
                    val id = obj.stringOrNull("id")?.trim()?.takeIf { it.isNotEmpty() } ?: "toolu_${index + 1}"
                    val inputJson = (obj["input"] as? JsonObject)?.toString() ?: "{}"
                    toolCalls += AiToolCall(id = id, name = name, argumentsJson = inputJson)
                }
            }
        }
    }

    val text = textParts.joinToString("")
    if (text.isBlank() && toolCalls.isEmpty()) return null
    return AiChatTurnResult.Reply(
        text = text,
        toolCalls = toolCalls,
        reasoning = reasoningParts.joinToString("\n"),
        reasoningSignature = reasoningSignature,
        title = root.stringOrNull("title").orEmpty(),
        sources = sources.values.toList(),
        usage = parseUsageObject(root["usage"] as? JsonObject),
    )
}

internal fun collectServerToolSiteLookup(serverToolCalls: JsonArray?): Map<String, String> {
    if (serverToolCalls == null) return emptyMap()
    val map = linkedMapOf<String, String>()
    serverToolCalls.forEach { step ->
        val stepObj = step as? JsonObject ?: return@forEach
        val calls = stepObj["calls"] as? JsonArray ?: return@forEach
        calls.forEach { call ->
            val callObj = call as? JsonObject ?: return@forEach
            val sourcesArr = callObj["sources"] as? JsonArray
            sourcesArr?.forEach { src ->
                val srcObj = src as? JsonObject ?: return@forEach
                val url = srcObj.stringOrNull("url")?.trim().orEmpty()
                val site = srcObj.stringOrNull("site_name")?.trim().orEmpty()
                if (url.isNotEmpty() && site.isNotEmpty()) {
                    map[url] = site
                }
            }
        }
    }
    return map
}

internal fun extractSourcesFromAnnotations(
    annotations: JsonArray?,
    siteLookup: Map<String, String>,
): List<AiSourceCitation> {
    if (annotations == null) return emptyList()
    val result = linkedMapOf<String, AiSourceCitation>()
    annotations.forEach { ann ->
        val obj = ann as? JsonObject ?: return@forEach
        val nested = obj["url_citation"] as? JsonObject ?: obj
        val url = nested.stringOrNull("url")?.trim().orEmpty()
        if (url.isEmpty()) return@forEach
        val title = nested.stringOrNull("title")?.trim().orEmpty().ifEmpty { url }
        val site = nested.stringOrNull("site_name")?.trim().orEmpty().ifEmpty { siteLookup[url].orEmpty() }
        result.putIfAbsent(url, AiSourceCitation(title = title, url = url, siteName = site))
    }
    return result.values.toList()
}

internal fun parseUsageObject(usageObj: JsonObject?): AiTokenUsage? {
    if (usageObj == null) return null
    val promptTokens = usageObj.intOrNull("prompt_tokens")
        ?: usageObj.intOrNull("input_tokens")
        ?: 0
    val completionTokens = usageObj.intOrNull("completion_tokens")
        ?: usageObj.intOrNull("output_tokens")
        ?: 0
    val promptDetails = usageObj["prompt_tokens_details"] as? JsonObject
    val inputDetails = usageObj["input_tokens_details"] as? JsonObject
    val cacheHitTokens = usageObj.intOrNull("prompt_cache_hit_tokens")
        ?: usageObj.intOrNull("cache_read_input_tokens")
        ?: promptDetails?.intOrNull("cached_tokens")
        ?: inputDetails?.intOrNull("cached_tokens")
        ?: 0
    val completionDetails = usageObj["completion_tokens_details"] as? JsonObject
    val outputDetails = usageObj["output_tokens_details"] as? JsonObject
    val reasoningTokens = completionDetails?.intOrNull("reasoning_tokens")
        ?: outputDetails?.intOrNull("reasoning_tokens")
        ?: 0
    val serverToolUse = usageObj["server_tool_use"] as? JsonObject
    val searchCalls = serverToolUse?.intOrNull("tool_search")
        ?: serverToolUse?.intOrNull("web_search_requests")
        ?: 0
    val fetchCalls = serverToolUse?.intOrNull("tool_fetch")
        ?: serverToolUse?.intOrNull("web_fetch_requests")
        ?: 0
    return AiTokenUsage(
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        cacheHitTokens = cacheHitTokens,
        reasoningTokens = reasoningTokens,
        searchCalls = searchCalls,
        fetchCalls = fetchCalls,
    )
}

internal fun normalizeStrictSchema(schema: JsonObject): JsonObject {
    fun transformElement(el: JsonElement): JsonElement = when (el) {
        is JsonObject -> {
            val typeStr = (el["type"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            val props = el["properties"] as? JsonObject
            val isObjectSchema = typeStr == "object" || props != null
            buildJsonObject {
                el.forEach { (k, v) ->
                    when (k) {
                        "properties" -> if (v is JsonObject) {
                            putJsonObject("properties") {
                                v.forEach { (pk, pv) -> put(pk, transformElement(pv)) }
                            }
                        } else {
                            put(k, v)
                        }
                        "items" -> put(k, transformElement(v))
                        "anyOf" -> if (v is JsonArray) {
                            putJsonArray("anyOf") { v.forEach { add(transformElement(it)) } }
                        } else {
                            put(k, v)
                        }
                        "required", "additionalProperties" -> if (!isObjectSchema) put(k, v)
                        else -> put(k, v)
                    }
                }
                if (isObjectSchema) {
                    val allKeys = props?.keys?.toList().orEmpty()
                    putJsonArray("required") { allKeys.forEach { add(it) } }
                    put("additionalProperties", false)
                }
            }
        }
        is JsonArray -> buildJsonArray { el.forEach { add(transformElement(it)) } }
        else -> el
    }
    return transformElement(schema) as? JsonObject ?: schema
}

private fun JsonObject.stringOrNull(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.intOrNull(key: String): Int? =
    (this[key] as? JsonPrimitive)?.content?.toIntOrNull()

private fun stripKnownSuffixes(
    trimmed: String,
    uri: URI,
    keepSuffix: String,
): String {
    val path = uri.path?.trimEnd('/').orEmpty()
    if (path.endsWith(keepSuffix, ignoreCase = true)) {
        return trimmed
    }
    KNOWN_ENDPOINT_SUFFIXES.forEach { suffix ->
        if (path.endsWith(suffix, ignoreCase = true)) {
            return trimmed.dropLast(suffix.length).trimEnd('/')
        }
    }
    return trimmed
}

private fun parseJsonObjectOrEmpty(raw: String): JsonObject {
    if (raw.isBlank()) return JsonObject(emptyMap())
    return runCatching { WIRE_JSON.parseToJsonElement(raw) as? JsonObject }.getOrNull()
        ?: JsonObject(emptyMap())
}

private fun parseSchemaJsonObject(raw: String): JsonObject {
    val parsed = parseJsonObjectOrEmpty(raw)
    if (parsed.isNotEmpty()) return parsed
    return buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {}
    }
}
