package com.example.data.ganj

import android.content.Context
import android.util.Log
import com.example.data.SavedMatch
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Date
import java.util.UUID

private const val TAG = "GanjRepository"
private const val GANJOOR_POETS_API = "https://api.ganjoor.net/api/ganjoor/poets"

class GanjRepository(private val dao: GanjDao) {

    constructor(context: Context) : this(GanjDatabase.getInstance(context).ganjDao())

    val allPoetsWithBooks: Flow<List<PoetWithBooks>> = dao.observeAllPoetsWithBooks()

    val localMatches: Flow<List<SavedMatch>> = dao.observeLocalMatches().map { items ->
        items.map { entity ->
            SavedMatch(
                id = entity.id,
                startLetter = entity.startLetter,
                starterRole = entity.starterRole,
                userScore = entity.userScore.toLong(),
                aiScore = entity.aiScore.toLong(),
                userVerseCount = entity.userVerseCount.toLong(),
                aiVerseCount = entity.aiVerseCount.toLong(),
                hintsUsed = entity.hintsUsed.toLong(),
                surrendered = entity.surrendered,
                lastVersePreview = entity.lastVersePreview,
                createdAt = Timestamp(Date(entity.createdAtMillis))
            )
        }
    }

    suspend fun ensureSeeded() {
        if (dao.getPoetCount() == 0 || dao.getVerseCount() == 0) {
            dao.replaceCatalog(
                poets = GanjSeedData.buildSeedPoets(),
                books = GanjSeedData.buildSeedBooks(),
                verses = GanjVerseSeedData.buildSeedVerses()
            )
        }
    }

    suspend fun getAllVerses(): List<PoemVerseEntity> {
        ensureSeeded()
        return dao.getAllVerses()
    }

    suspend fun getVersesByStartLetter(startLetter: Char): List<PoemVerseEntity> {
        ensureSeeded()
        return dao.getVersesByStartLetter(startLetter.toString())
    }

    suspend fun saveLocalMatch(
        startLetter: Char,
        starterRole: String,
        userScore: Int,
        aiScore: Int,
        userVerseCount: Int,
        aiVerseCount: Int,
        hintsUsed: Int,
        surrendered: Boolean,
        lastVersePreview: String
    ) {
        dao.insertLocalMatch(
            LocalMatchEntity(
                id = "local_${UUID.randomUUID()}",
                startLetter = startLetter.toString(),
                starterRole = starterRole,
                userScore = userScore,
                aiScore = aiScore,
                userVerseCount = userVerseCount,
                aiVerseCount = aiVerseCount,
                hintsUsed = hintsUsed,
                surrendered = surrendered,
                lastVersePreview = lastVersePreview,
                createdAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteLocalMatch(matchId: String) {
        dao.deleteLocalMatch(matchId)
    }

    /**
     * Fetches official portrait URLs from Ganjoor public API (same backend used by aminkvh/Ganj)
     * when online, keeping all Room poet images accurate.
     */
    suspend fun syncGanjoorPoetImagesIfOnline() = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(GANJOOR_POETS_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@withContext
            }
            val payload = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val array = JSONArray(payload)
            val remoteImagesByName = mutableMapOf<String, String>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                val nickname = obj.optString("nickname").trim()
                val rawImageUrl = obj.optString("imageUrl").trim()
                if (rawImageUrl.isBlank()) continue
                val fullImageUrl = if (rawImageUrl.startsWith("http")) {
                    rawImageUrl
                } else {
                    "https://api.ganjoor.net$rawImageUrl"
                }
                if (name.isNotBlank()) remoteImagesByName[normalizeName(name)] = fullImageUrl
                if (nickname.isNotBlank()) remoteImagesByName[normalizeName(nickname)] = fullImageUrl
            }

            val localPoets = dao.getAllPoets()
            for (poet in localPoets) {
                val matched = remoteImagesByName[normalizeName(poet.name)]
                    ?: remoteImagesByName[normalizeName(poet.fullName)]
                    ?: remoteImagesByName.entries.firstOrNull { (remoteKey, _) ->
                        normalizeName(poet.name).length >= 3 && remoteKey.contains(normalizeName(poet.name))
                    }?.value
                if (!matched.isNullOrBlank() && matched != poet.imageUrl) {
                    dao.updatePoetImageUrl(poet.id, matched)
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Skipping live Ganjoor portrait sync (offline or unreachable): ${e.message}")
        }
    }

    private fun normalizeName(raw: String): String {
        return raw
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace("‌", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
