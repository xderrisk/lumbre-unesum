package ec.edu.unesum.lumbre.data

import android.content.Context
import android.net.Uri
import android.os.FileObserver
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One carousel item stored locally in the app's own media directory. */
data class MediaEntry(
    val name: String,
    val uri: Uri,
    val isVideo: Boolean,
)

/** One item in the RTDB `media` manifest (written by an admin on the phone). */
data class MediaManifestEntry(
    val id: String,
    val name: String,
    val path: String,
    val size: Long,
    val contentType: String?,
)

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp")

fun isVideoName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS

fun isImageName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS

/**
 * Media storage lives in the app's own external files directory (`media/`).
 * The TV syncs it from Firebase Storage guided by the RTDB `media` manifest;
 * the phone (admin) uploads/deletes through the same manifest + Storage.
 */
class MediaRepository(private val context: Context) {

    private val storage: FirebaseStorage by lazy { FirebaseStorage.getInstance() }
    private val database: FirebaseDatabase by lazy { FirebaseDatabase.getInstance() }

    fun mediaDir(): File {
        val dir = context.getExternalFilesDir("media") ?: File(context.filesDir, "media")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun localNameFor(entry: MediaManifestEntry): String {
        val ext = entry.name.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }
        return if (ext.isEmpty()) entry.id else "${entry.id}.$ext"
    }

    private fun loadMedia(): List<MediaEntry> {
        val dir = mediaDir()
        return dir.listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".") && (isImageName(it.name) || isVideoName(it.name)) }
            ?.sortedBy { it.name.lowercase() }
            ?.map { MediaEntry(it.name, Uri.fromFile(it), isVideoName(it.name)) }
            ?: emptyList()
    }

    /** Local media files, reloaded whenever the media directory changes. */
    fun observeMedia(): Flow<List<MediaEntry>> = callbackFlow {
        fun reload() {
            trySend(loadMedia())
        }
        reload()
        val mask = FileObserver.CREATE or FileObserver.DELETE or FileObserver.MOVED_FROM or
            FileObserver.MOVED_TO or FileObserver.DELETE_SELF or FileObserver.MOVE_SELF or
            FileObserver.CLOSE_WRITE
        val observer = object : FileObserver(mediaDir().absolutePath, mask) {
            override fun onEvent(event: Int, path: String?) {
                reload()
            }
        }
        observer.startWatching()
        awaitClose { observer.stopWatching() }
    }.flowOn(Dispatchers.IO)

    /** Realtime RTDB `media` manifest (requires authentication). */
    fun observeManifest(): Flow<List<MediaManifestEntry>> = callbackFlow {
        val ref = database.getReference("media")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val entries = snapshot.children.mapNotNull { child ->
                    @Suppress("UNCHECKED_CAST")
                    val value = child.value as? Map<String, Any?> ?: return@mapNotNull null
                    val id = child.key ?: return@mapNotNull null
                    MediaManifestEntry(
                        id = id,
                        name = value["name"] as? String ?: id,
                        path = value["path"] as? String ?: return@mapNotNull null,
                        size = (value["size"] as? Number)?.toLong() ?: 0L,
                        contentType = value["contentType"] as? String,
                    )
                }
                trySend(entries.sortedBy { it.name.lowercase() })
            }

            override fun onCancelled(error: DatabaseError) {
                // A permission-denied right after anonymous sign-in is a
                // transient auth-propagation race: keep the listener
                // registered and the SDK retries once the token lands.
                // Closing the flow here would kill TV sync until restart.
                if (error.code != DatabaseError.PERMISSION_DENIED) {
                    close(error.toException())
                }
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /** Silent anonymous sign-in so the (login-less) TV can read Storage/RTDB. */
    suspend fun ensureAnonymousSignIn() {
        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser == null) {
            auth.signInAnonymously().await()
        }
        // Prime the ID token so RTDB/Storage auth is warm before listening.
        auth.currentUser?.getIdToken(true)?.await()
    }

    /**
     * Downloads manifest entries missing locally and deletes local files no
     * longer in the manifest. Runs entirely against the local directory, so
     * the carousel keeps playing downloaded media while offline.
     */
    suspend fun syncManifest(entries: List<MediaManifestEntry>) {
        withContext(Dispatchers.IO) {
            val dir = mediaDir()
            val desired = entries.map { localNameFor(it) }.toSet()
            for (entry in entries) {
                val target = File(dir, localNameFor(entry))
                if (target.exists()) continue
                val temp = File(dir, ".dl-${target.name}")
                try {
                    storage.reference.child(entry.path).getFile(temp).await()
                    temp.renameTo(target)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    temp.delete()
                }
            }
            dir.listFiles()?.forEach { file ->
                if (file.isFile && !file.name.startsWith(".") &&
                    (isImageName(file.name) || isVideoName(file.name)) && file.name !in desired
                ) {
                    file.delete()
                }
            }
        }
    }

    /** Downloads a (small) Storage object, e.g. an image for a list thumbnail. */
    suspend fun downloadBytes(path: String, maxBytes: Long): ByteArray =
        storage.reference.child(path).getBytes(maxBytes).await()

    /** Uploads [uri] to Storage and registers it in the manifest. */
    suspend fun uploadMedia(
        uri: Uri,
        displayName: String,
        size: Long,
        contentType: String?,
        onProgress: (transferred: Long, total: Long) -> Unit,
    ) {
        val id = UUID.randomUUID().toString()
        val path = "media/$id"
        val metadata = StorageMetadata.Builder().apply {
            if (contentType != null) setContentType(contentType)
        }.build()
        val task = storage.reference.child(path).putFile(uri, metadata)
        try {
            suspendCancellableCoroutine<Unit> { continuation ->
                task.addOnProgressListener { onProgress(it.bytesTransferred, it.totalByteCount) }
                task.addOnSuccessListener { continuation.resume(Unit) }
                task.addOnFailureListener { continuation.resumeWithException(it) }
                task.addOnCanceledListener { continuation.cancel(CancellationException("Upload canceled")) }
                continuation.invokeOnCancellation { task.cancel() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { storage.reference.child(path).delete().await() }
            throw e
        }
        val entry = mapOf(
            "name" to displayName,
            "path" to path,
            "size" to size,
            "contentType" to contentType,
        )
        database.getReference("media").child(id).setValue(entry).await()
    }

    /** Deletes the Storage object and its manifest entry. */
    suspend fun deleteMedia(entry: MediaManifestEntry) {
        storage.reference.child(entry.path).delete().await()
        database.getReference("media").child(entry.id).removeValue().await()
    }
}
