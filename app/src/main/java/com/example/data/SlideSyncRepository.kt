package com.example.data

import android.content.Context
import com.example.R
import com.example.model.BoardEmbedHelper
import com.example.model.SlideDeck
import com.example.model.SlideProvider
import com.example.model.UserSyncProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SlideSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to sync slides.")

    fun observeProfile(userId: String): Flow<UserSyncProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val docRef = db.collection(USERS_COLLECTION).document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserSyncProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                },
        )
    }

    fun observeDecks(userId: String): Flow<List<SlideDeck>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val colRef = db.collection(USERS_COLLECTION)
            .document(userId)
            .collection(SLIDE_DECKS_COLLECTION)
        emitAll(
            colRef.orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SlideDeck::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, colRef.path)
                    }
                    throw error
                },
        )
    }

    suspend fun ensureProfile(user: FirebaseUser): Result<Unit> {
        val docPath = "$USERS_COLLECTION/${user.uid}"
        return try {
            val uid = requireUserId()
            check(uid == user.uid) { "Signed-in user mismatch." }
            val docRef = db.collection(USERS_COLLECTION).document(uid)
            val existing = docRef.get().await()
            val safeName = user.displayName.orEmpty().trim().take(100)
            val safeEmail = user.email.orEmpty().trim().take(254)
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "oneDriveAccountHint" to "",
                    "oneDriveEnabled" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "email" to safeEmail,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveOneDriveConnection(
        userId: String,
        accountHint: String,
        enabled: Boolean,
    ): Result<Unit> {
        val docPath = "$USERS_COLLECTION/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val cleanHint = accountHint.trim().take(254)
            val docRef = db.collection(USERS_COLLECTION).document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val user = auth.currentUser
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to user?.displayName.orEmpty().trim().take(100),
                        "email" to user?.email.orEmpty().trim().take(254),
                        "oneDriveAccountHint" to cleanHint,
                        "oneDriveEnabled" to enabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "oneDriveAccountHint" to cleanHint,
                        "oneDriveEnabled" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addDeck(
        userId: String,
        title: String,
        provider: SlideProvider,
        rawUrl: String,
        notes: String = "",
        fileName: String = "",
    ): Result<Unit> {
        var docPath = "$USERS_COLLECTION/$userId/$SLIDE_DECKS_COLLECTION"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "Enter a presentation title." }
            val cleanUrl = rawUrl.trim().take(2048)
            require(BoardEmbedHelper.isSafeHttpUrl(cleanUrl)) {
                "Enter a valid http:// or https:// presentation link."
            }
            val cleanEmbed = BoardEmbedHelper.toEmbedUrl(cleanUrl).take(2048)
            val cleanNotes = notes.trim().take(1000)
            val cleanFileName = fileName.trim().take(200)

            val docRef = db.collection(USERS_COLLECTION)
                .document(uid)
                .collection(SLIDE_DECKS_COLLECTION)
                .document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "provider" to provider.name,
                "url" to cleanUrl,
                "embedUrl" to cleanEmbed,
                "notes" to cleanNotes,
                "fileName" to cleanFileName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDeck(
        userId: String,
        deckId: String,
        title: String,
        provider: SlideProvider,
        rawUrl: String,
        notes: String,
        fileName: String = "",
    ): Result<Unit> {
        val docPath = "$USERS_COLLECTION/$userId/$SLIDE_DECKS_COLLECTION/$deckId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(deckId.isNotBlank()) { "Deck ID must not be blank." }
            val cleanTitle = title.trim().take(120)
            require(cleanTitle.isNotEmpty()) { "Enter a presentation title." }
            val cleanUrl = rawUrl.trim().take(2048)
            require(BoardEmbedHelper.isSafeHttpUrl(cleanUrl)) {
                "Enter a valid http:// or https:// presentation link."
            }
            val cleanEmbed = BoardEmbedHelper.toEmbedUrl(cleanUrl).take(2048)
            val cleanNotes = notes.trim().take(1000)
            val cleanFileName = fileName.trim().take(200)

            db.collection(USERS_COLLECTION)
                .document(uid)
                .collection(SLIDE_DECKS_COLLECTION)
                .document(deckId)
                .update(
                    mapOf(
                        "title" to cleanTitle,
                        "provider" to provider.name,
                        "url" to cleanUrl,
                        "embedUrl" to cleanEmbed,
                        "notes" to cleanNotes,
                        "fileName" to cleanFileName,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDeck(userId: String, deckId: String): Result<Unit> {
        val docPath = "$USERS_COLLECTION/$userId/$SLIDE_DECKS_COLLECTION/$deckId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(deckId.isNotBlank()) { "Deck ID must not be blank." }
            db.collection(USERS_COLLECTION)
                .document(uid)
                .collection(SLIDE_DECKS_COLLECTION)
                .document(deckId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val USERS_COLLECTION = "users"
        const val SLIDE_DECKS_COLLECTION = "slideDecks"
    }
}
