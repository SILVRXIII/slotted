package com.slotted.app.scrape

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class HttpException(val code: Int, message: String) : IOException(message)

object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private const val UA = "Slotted/0.1 (Android retro frontend)"
    val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun getText(url: String, headers: Map<String, String> = emptyMap()): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("User-Agent", UA).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.build()
        client.newCall(req).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw HttpException(r.code, "HTTP ${r.code}: ${body.take(200)}")
            body
        }
    }

    suspend fun getJson(url: String, headers: Map<String, String> = emptyMap()): JsonElement =
        json.parseToJsonElement(getText(url, headers))

    /** Downloads to [dest]; returns false on 404 so callers can try the next source. */
    suspend fun download(url: String, dest: File, headers: Map<String, String> = emptyMap()): Boolean =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url).header("User-Agent", UA).apply {
                headers.forEach { (k, v) -> header(k, v) }
            }.build()
            client.newCall(req).execute().use { r ->
                if (r.code == 404) return@withContext false
                if (!r.isSuccessful) throw HttpException(r.code, "HTTP ${r.code} for $url")
                val type = r.header("Content-Type").orEmpty()
                if (type.startsWith("text/") || type.contains("json")) return@withContext false
                dest.parentFile?.mkdirs()
                val tmp = File(dest.path + ".part")
                r.body!!.byteStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
                if (tmp.length() < 128) { tmp.delete(); return@withContext false }
                dest.delete()
                tmp.renameTo(dest)
            }
        }
}

// ---- small JSON helpers so we don't need a model class for every API ----

operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
operator fun JsonElement?.get(index: Int): JsonElement? = (this as? JsonArray)?.getOrNull(index)
val JsonElement?.str: String? get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.takeIf { it.isNotBlank() }
val JsonElement?.arr: List<JsonElement> get() = (this as? JsonArray) ?: emptyList()
val JsonElement?.obj: JsonObject? get() = this as? JsonObject

/** Normalises titles for fuzzy matching: "The Legend of Zelda: A Link to the Past" -> "legendofzeldalinktothepast" */
fun normTitle(s: String): String = s.lowercase()
    .replace(Regex("[\\(\\[].*?[\\)\\]]"), "")
    .replace(Regex("\\b(the|a|an)\\b"), "")
    .replace("&", "and")
    .replace(Regex("[^a-z0-9]"), "")

fun similarity(a: String, b: String): Double {
    val x = normTitle(a); val y = normTitle(b)
    if (x.isEmpty() || y.isEmpty()) return 0.0
    if (x == y) return 1.0
    // Levenshtein ratio
    val d = Array(x.length + 1) { IntArray(y.length + 1) }
    for (i in 0..x.length) d[i][0] = i
    for (j in 0..y.length) d[0][j] = j
    for (i in 1..x.length) for (j in 1..y.length) {
        d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (x[i - 1] == y[j - 1]) 0 else 1)
    }
    return 1.0 - d[x.length][y.length].toDouble() / maxOf(x.length, y.length)
}
