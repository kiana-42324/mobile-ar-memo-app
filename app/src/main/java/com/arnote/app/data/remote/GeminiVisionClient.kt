package com.arnote.app.data.remote

import android.util.Base64
import android.util.Log
import com.arnote.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "GeminiVisionClient"

/**
 * Minimal client for Google Gemini 1.5 Flash (vision) via the REST API.
 *
 * Uses the simple `generativelanguage.googleapis.com` endpoint + API key auth,
 * which is the fastest way to prototype. For production, route through your own
 * backend to keep the key off-device.
 */
@Singleton
class GeminiVisionClient @Inject constructor(
    private val okHttp: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mediaType = "application/json".toMediaType()

    /**
     * Models tried in order. Free-tier quota for `gemini-2.0-flash` is currently
     * `limit: 0` for many newly-created keys — so we fall back to 2.5 / 1.5 flash
     * variants which still have a generous free RPM/RPD allowance.
     */
    private val modelChain = listOf(
        "gemini-flash-latest",
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite",
        "gemini-1.5-flash-latest",
        "gemini-1.5-flash-8b-latest",
    )

    /** Returns a Korean, one-paragraph description of the scene. */
    suspend fun describeScene(
        imageJpeg: ByteArray,
        userTitle: String,
        userContent: String,
    ): String = withContext(Dispatchers.IO) {
        if (BuildConfig.GEMINI_API_KEY.isEmpty()) {
            Log.w(TAG, "GEMINI_API_KEY empty — check local.properties + rebuild")
            return@withContext ""
        }
        if (imageJpeg.isEmpty()) {
            Log.w(TAG, "image bytes empty — PixelCopy capture likely failed")
            return@withContext ""
        }
        Log.d(TAG, "describeScene: jpeg=${imageJpeg.size} bytes, title=$userTitle")

        val prompt = buildString {
            append("당신은 현장 안전 점검 보조입니다. 주어진 현장 사진을 보고 ")
            append("상황을 1~2 문장으로 간결하고 명확한 한국어로 설명하세요. ")
            append("사용자 메모가 보조 자료이며, 제목='$userTitle', 내용='$userContent' 입니다. ")
            append("사진에서 눈에 띄는 위험요소나 대상물을 포함해 설명해 주세요.")
        }

        val body = GeminiRequest(
            contents = listOf(
                Content(
                    parts = listOf(
                        Part(text = prompt),
                        Part(
                            inlineData = InlineData(
                                mimeType = "image/jpeg",
                                data = Base64.encodeToString(imageJpeg, Base64.NO_WRAP),
                            )
                        ),
                    )
                )
            ),
            generationConfig = GenerationConfig(temperature = 0.4, maxOutputTokens = 256),
        )
        val payload = json.encodeToString(GeminiRequest.serializer(), body)

        for (model in modelChain) {
            val result = callModel(model, payload)
            if (result.text.isNotEmpty()) {
                Log.d(TAG, "Gemini OK via $model (${result.text.length} chars)")
                return@withContext result.text
            }
            // Only fall through to the next model on quota / not-found errors.
            // For other failures (auth, malformed body, server) bail immediately.
            if (!result.shouldFallback) {
                Log.e(TAG, "Gemini hard failure on $model — not falling back")
                return@withContext ""
            }
            Log.w(TAG, "Gemini $model unavailable (${result.code}), trying next model")
        }
        Log.e(TAG, "All Gemini models exhausted, returning empty description")
        ""
    }

    private data class CallResult(val text: String, val code: Int, val shouldFallback: Boolean)

    private fun callModel(model: String, payload: String): CallResult {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/" +
            "$model:generateContent?key=${BuildConfig.GEMINI_API_KEY}"
        val request = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(mediaType))
            .build()
        return okHttp.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                Log.e(TAG, "Gemini HTTP ${resp.code} on $model: ${raw.take(400)}")
                // 429 (quota), 404 (model not found for key), 403 (model not
                // enabled) → try the next candidate. Auth (401) / 5xx → stop.
                val fallback = resp.code == 429 || resp.code == 404 || resp.code == 403
                CallResult("", resp.code, fallback)
            } else {
                Log.d(TAG, "Gemini HTTP ${resp.code} on $model (${raw.length} bytes)")
                val text = runCatching {
                    json.decodeFromString(GeminiResponse.serializer(), raw)
                        .candidates?.firstOrNull()
                        ?.content?.parts?.firstOrNull()
                        ?.text.orEmpty()
                }.onFailure { Log.e(TAG, "parse failed on $model", it) }
                 .getOrDefault("")
                CallResult(text, resp.code, shouldFallback = text.isEmpty())
            }
        }
    }

    @Serializable
    private data class GeminiRequest(
        val contents: List<Content>,
        val generationConfig: GenerationConfig,
    )

    @Serializable
    private data class Content(val parts: List<Part>, val role: String? = null)

    @Serializable
    private data class Part(
        val text: String? = null,
        @SerialName("inline_data") val inlineData: InlineData? = null,
    )

    @Serializable
    private data class InlineData(
        @SerialName("mime_type") val mimeType: String,
        val data: String,
    )

    @Serializable
    private data class GenerationConfig(
        val temperature: Double,
        @SerialName("maxOutputTokens") val maxOutputTokens: Int,
    )

    @Serializable
    private data class GeminiResponse(val candidates: List<Candidate>? = null)

    @Serializable
    private data class Candidate(val content: Content? = null)
}
