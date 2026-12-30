package ru.animemars.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

object Net {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", "AnimeMars/1.0 (Android)").build())
        }
        .build()

    fun <T> create(baseUrl: String, service: Class<T>): T {
        val url = baseUrl.trim().trimEnd('/') + "/"
        return Retrofit.Builder().baseUrl(url).client(client).build().create(service)
    }
}

fun ResponseBody.json(): JsonElement = use { Json.parseToJsonElement(it.string()) }

val JsonElement?.obj: JsonObject? get() = this as? JsonObject
val JsonElement?.arr: List<JsonElement> get() = (this as? JsonArray) ?: emptyList()
operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
val JsonElement?.str: String?
    get() = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.takeIf { it.isNotBlank() }
val JsonElement?.int: Int? get() = str?.toDoubleOrNull()?.toInt()
val JsonElement?.double: Double? get() = str?.toDoubleOrNull()

fun segment(start: Double?, end: Double?): Segment? =
    if (start != null && end != null && end > start) Segment(start.toInt(), end.toInt()) else null
