package com.novatv.app.data

import android.content.Context
import com.novatv.app.BuildConfig
import com.novatv.app.data.source.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class Review(
    val name: String,
    val rating: Float,
    val comment: String,
    val createdAt: Long
)

/**
 * User reviews. With Firebase configured (app/google-services.json) they are shared through
 * Cloud Firestore's REST API, so every user sees everyone's reviews. Without it they stay on the device.
 */
object ReviewsRepo {
    private const val PREF = "aljoud_reviews"
    private const val KEY = "local"
    private const val COLLECTION = "reviews"

    val isShared: Boolean
        get() = BuildConfig.FIREBASE_PROJECT_ID.isNotBlank() && BuildConfig.FIREBASE_API_KEY.isNotBlank()

    private val baseUrl: String
        get() = "https://firestore.googleapis.com/v1/projects/${BuildConfig.FIREBASE_PROJECT_ID}" +
            "/databases/(default)/documents/$COLLECTION"

    fun validate(name: String, rating: Float, comment: String): String? = when {
        name.isBlank() -> "اكتب اسمك"
        name.length > 30 -> "الاسم طويل (30 حرف كحد أقصى)"
        rating < 0.5f -> "اختر عدد النجوم"
        comment.length > 300 -> "التعليق طويل (300 حرف كحد أقصى)"
        else -> null
    }

    suspend fun list(ctx: Context): List<Review> = withContext(Dispatchers.IO) {
        if (!isShared) return@withContext loadLocal(ctx)
        val url = "$baseUrl?pageSize=60&orderBy=createdAt%20desc&key=${BuildConfig.FIREBASE_API_KEY}"
        val req = Request.Builder().url(url).get().build()
        Http.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val docs = JSONObject(resp.body?.string().orEmpty()).optJSONArray("documents") ?: JSONArray()
            (0 until docs.length()).mapNotNull { i ->
                val f = docs.getJSONObject(i).optJSONObject("fields") ?: return@mapNotNull null
                Review(
                    name = f.optJSONObject("name")?.optString("stringValue").orEmpty(),
                    rating = (f.optJSONObject("rating")?.let {
                        if (it.has("doubleValue")) it.optDouble("doubleValue") else it.optString("integerValue").toDoubleOrNull()
                    } ?: 0.0).toFloat(),
                    comment = f.optJSONObject("comment")?.optString("stringValue").orEmpty(),
                    createdAt = f.optJSONObject("createdAt")?.optString("integerValue")?.toLongOrNull() ?: 0L
                )
            }
        }
    }

    suspend fun add(ctx: Context, review: Review) = withContext(Dispatchers.IO) {
        if (!isShared) {
            saveLocal(ctx, listOf(review) + loadLocal(ctx))
            return@withContext
        }
        val body = JSONObject().put(
            "fields", JSONObject()
                .put("name", JSONObject().put("stringValue", review.name))
                .put("rating", JSONObject().put("doubleValue", review.rating.toDouble()))
                .put("comment", JSONObject().put("stringValue", review.comment))
                .put("createdAt", JSONObject().put("integerValue", review.createdAt.toString()))
        ).toString()
        val req = Request.Builder()
            .url("$baseUrl?key=${BuildConfig.FIREBASE_API_KEY}")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        Http.client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
        }
    }

    private fun loadLocal(ctx: Context): List<Review> {
        val raw = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Review(o.optString("name"), o.optDouble("rating").toFloat(), o.optString("comment"), o.optLong("createdAt"))
            }
        }.getOrDefault(emptyList())
    }

    private fun saveLocal(ctx: Context, list: List<Review>) {
        val arr = JSONArray()
        list.take(100).forEach {
            arr.put(JSONObject().put("name", it.name).put("rating", it.rating.toDouble())
                .put("comment", it.comment).put("createdAt", it.createdAt))
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }
}
