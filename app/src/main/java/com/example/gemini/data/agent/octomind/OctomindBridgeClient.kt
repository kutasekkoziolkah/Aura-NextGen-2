package com.example.gemini.data.agent.octomind

import com.example.gemini.data.preferences.AuthPreferences
import com.example.gemini.data.remote.AgyBridgeService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

val OctomindJson = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true; isLenient = true }
private val jsonType = "application/json".toMediaType()

@Serializable
data class OctomindStatus(
    val success: Boolean = false,
    val installed: Boolean = false,
    val installable: Boolean = false,
    val running: Int = 0,
    val binary: String? = null,
    val version: String? = null,
    val error: String? = null,
    val logs: List<String>? = null
)

@Serializable
data class OctomindModel(val id: String = "", val display_name: String = "")

@Serializable
data class OctomindCliJob(
    val kind: String = "",
    val running: Boolean = false,
    val exit_code: Int? = null,
    val version: String? = null,
    val log: String = ""
)

/** One line of Octomind's `--format jsonl` output (or a `done`/`error` frame from the bridge). */
data class OctomindEvent(
    val type: String,
    val content: String = "",
    val sessionId: String = "",
    val costUsd: Double? = null,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val exitCode: Int? = null,
    val error: String? = null
)

class OctomindUnavailableException(message: String, val disabled: Boolean = false) : Exception(message)

/** Talks to `/api/octomind/` on the bridge (status, install job, models, one streaming chat turn, stop). */
class OctomindBridgeClient(private val bridge: AgyBridgeService = AgyBridgeService.instance) {
    private fun url(path: String) = AuthPreferences.currentBridgeHttpUrl.trimEnd('/') + "/api/octomind" + path

    /** A turn can run for many minutes; the default 30 s read timeout would cut the stream. */
    private val client by lazy {
        bridge.client.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).writeTimeout(2, TimeUnit.MINUTES).build()
    }

    private suspend fun execute(request: Request): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code == 404 && !text.trimStart().startsWith("{")) {
                throw OctomindUnavailableException("This server has no Octomind support yet. Update the server.")
            }
            if (resp.code == 503 && text.contains("\"disabled\":true")) {
                throw OctomindUnavailableException("Octomind is turned off on the server.", disabled = true)
            }
            text
        }
    }

    private fun post(path: String, body: JsonObject) = Request.Builder().url(url(path))
        .post(OctomindJson.encodeToString(JsonElement.serializer(), body).toRequestBody(jsonType)).build()

    suspend fun status(): Result<OctomindStatus> = runCatching {
        OctomindJson.decodeFromString<OctomindStatus>(execute(Request.Builder().url(url("/status")).get().build()))
    }

    suspend fun models(): Result<List<OctomindModel>> = runCatching {
        val o = OctomindJson.parseToJsonElement(execute(Request.Builder().url(url("/models")).get().build())).jsonObject
        o["models"]?.toString()?.let { OctomindJson.decodeFromString<List<OctomindModel>>(it) } ?: emptyList()
    }

    suspend fun startCliJob(action: String): Result<OctomindCliJob> = runCatching {
        val o = OctomindJson.parseToJsonElement(execute(post("/cli/$action", buildJsonObject {}))).jsonObject
        if (o["success"]?.jsonPrimitive?.content != "true") error(o["error"]?.toString() ?: "Could not start the $action")
        o["job"]?.toString()?.let { OctomindJson.decodeFromString<OctomindCliJob>(it) } ?: OctomindCliJob(kind = action, running = true)
    }

    suspend fun cliJob(): Result<OctomindCliJob?> = runCatching {
        val o = OctomindJson.parseToJsonElement(execute(Request.Builder().url(url("/cli/job")).get().build())).jsonObject
        o["job"]?.toString()?.let { OctomindJson.decodeFromString<OctomindCliJob>(it) }
    }

    suspend fun stop(sessionId: String): Result<Unit> = runCatching {
        execute(post("/stop", buildJsonObject { put("session_id", sessionId) }))
    }

    /** Streams one turn. Cancelling the collected flow cancels the CLI process through OkHttp's call. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun chat(sessionId: String, message: String, model: String, projectPath: String): Flow<OctomindEvent> = callbackFlow {
        val body = buildJsonObject {
            put("session_id", sessionId)
            put("message", message)
            if (model.isNotBlank()) put("model", model)
            if (projectPath.isNotBlank()) put("project_path", projectPath)
        }
        val request = post("/chat", body)
        val call: Call = client.newCall(request)
        val pump = launch(Dispatchers.IO) {
            try {
                call.execute().use { response: Response ->
                    val source = response.body?.source()
                    if (source == null) {
                        trySend(OctomindEvent(type = "error", error = "The server sent no output"))
                        return@use
                    }
                    if (!response.isSuccessful) {
                        val text = source.readUtf8().take(2000)
                        trySend(OctomindEvent(type = "error", error = text.ifBlank { "HTTP ${response.code}" }))
                        return@use
                    }
                    while (isActive && !channel.isClosedForSend) {
                        val line = source.readUtf8Line() ?: break
                        if (line.isBlank()) continue
                        runCatching { parseEvent(line) }.onSuccess { trySend(it) }
                    }
                }
            } catch (e: IOException) {
                if (isActive) trySend(OctomindEvent(type = "error", error = e.message ?: "Connection lost"))
            } catch (e: Exception) {
                if (isActive) trySend(OctomindEvent(type = "error", error = e.message ?: "Could not read the reply"))
            } finally {
                close()
            }
        }
        awaitClose {
            call.cancel()
            pump.cancel()
        }
    }.buffer(Channel.UNLIMITED)

    companion object {
        /** Parses a bridge line. Octomind's own frames pass through with their `type` field. */
        fun parseEvent(line: String): OctomindEvent {
            val o: JsonObject = OctomindJson.parseToJsonElement(line).jsonObject
            fun str(key: String) = o[key]?.let { if (it is JsonPrimitive) it.content else it.toString() }
            fun dbl(key: String) = o[key]?.let { runCatching { it.jsonPrimitive.content.toDouble() }.getOrNull() }
            fun int(key: String) = o[key]?.let { runCatching { it.jsonPrimitive.content.toInt() }.getOrNull() }
            val type = str("type") ?: "raw"
            val cost = o["cost"]?.let { c ->
                if (c is JsonObject) c["total_usd"]?.let { runCatching { it.jsonPrimitive.content.toDouble() }.getOrNull() } else null
            }
            return OctomindEvent(
                type = type,
                content = str("content").orEmpty(),
                sessionId = str("session_id").orEmpty(),
                costUsd = cost ?: dbl("cost_usd"),
                inputTokens = int("input_tokens"),
                outputTokens = int("output_tokens"),
                exitCode = int("exit_code"),
                error = str("error")
            )
        }
    }
}
