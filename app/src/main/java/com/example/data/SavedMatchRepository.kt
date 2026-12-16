package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class SavedMatch(
    @DocumentId val id: String = "",
    val userId: String = "",
    val startLetter: String = "",
    val starterRole: String = "USER",
    val userScore: Long = 0L,
    val aiScore: Long = 0L,
    val userVerseCount: Long = 0L,
    val aiVerseCount: Long = 0L,
    val hintsUsed: Long = 0L,
    val surrendered: Boolean = false,
    val lastVersePreview: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class SavedMatchRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("کاربر باید با حساب گوگل وارد شده باشد.")
    }

    fun observeMatches(userId: String): Flow<List<SavedMatch>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val uid = requireUserId()
        check(uid == userId) { "کاربر فعلی با شناسه درخواستی هم‌خوانی ندارد." }
        val path = "users/$uid/matches"

        emitAll(
            db.collection("users")
                .document(uid)
                .collection("matches")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedMatch::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveMatch(
        startLetter: Char,
        starterRole: String,
        userScore: Int,
        aiScore: Int,
        userVerseCount: Int,
        aiVerseCount: Int,
        hintsUsed: Int,
        surrendered: Boolean,
        lastVersePreview: String
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/matches"
        return try {
            val uid = requireUserId()
            val normalizedRole = if (starterRole == "AI") "AI" else "USER"
            val safeLetter = startLetter.toString().take(4).ifBlank { "ا" }
            val safePreview = lastVersePreview.trim().take(290)

            val docRef = db.collection("users").document(uid).collection("matches").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "startLetter" to safeLetter,
                "starterRole" to normalizedRole,
                "userScore" to userScore.coerceIn(0, 100_000).toLong(),
                "aiScore" to aiScore.coerceIn(0, 100_000).toLong(),
                "userVerseCount" to userVerseCount.coerceIn(0, 5_000).toLong(),
                "aiVerseCount" to aiVerseCount.coerceIn(0, 5_000).toLong(),
                "hintsUsed" to hintsUsed.coerceIn(0, 5_000).toLong(),
                "surrendered" to surrendered,
                "lastVersePreview" to safePreview,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMatch(matchId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/matches/$matchId"
        return try {
            val uid = requireUserId()
            require(matchId.isNotBlank() && matchId.length <= 128) { "شناسه بازی نامعتبر است." }
            val docRef = db.collection("users").document(uid).collection("matches").document(matchId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
