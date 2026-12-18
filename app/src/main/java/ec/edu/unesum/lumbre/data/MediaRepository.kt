package ec.edu.unesum.lumbre.data

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

/** One carousel item found under `Documents/Lumbre`. */
data class MediaEntry(
    val name: String,
    val uri: Uri,
    val isVideo: Boolean,
)

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp")

fun isVideoName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS

fun isImageName(name: String): Boolean = name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS

/**
 * Watches `Documents/Lumbre` under shared storage and reports its current
 * media files (images/videos), reloading automatically when files are
 * added, removed, or the folder appears. Direct file listing is merged
 * with a MediaStore query (deduplicated by name), so it works both on
 * permissive TV boxes and where only MediaStore access is granted.
 */
class MediaRepository(private val context: Context) {

    private fun mediaDir(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), MEDIA_FOLDER)

    private fun loadMedia(): List<MediaEntry> {
        val byName = linkedMapOf<String, MediaEntry>()

        // Direct files (TV boxes / legacy access / all-files access).
        mediaDir().listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val name = file.name
            if (isImageName(name) || isVideoName(name)) {
                byName[name.lowercase()] = MediaEntry(name, Uri.fromFile(file), isVideoName(name))
            }
        }

        // MediaStore (scoped-storage friendly; needs media permission).
        queryMediaStore(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false, byName)
        queryMediaStore(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true, byName)

        return byName.values.sortedBy { it.name.lowercase() }
    }

    private fun queryMediaStore(
        collection: Uri,
        isVideo: Boolean,
        into: MutableMap<String, MediaEntry>,
    ) {
        val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME)
        val (selection, args) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?" to arrayOf("Documents/$MEDIA_FOLDER/%")
        } else {
            "${MediaStore.MediaColumns.DATA} LIKE ?" to arrayOf("%/Documents/$MEDIA_FOLDER/%")
        }
        try {
            context.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx) ?: continue
                    if (!isImageName(name) && !isVideoName(name)) continue
                    val uri = ContentUris.withAppendedId(collection, cursor.getLong(idIdx))
                    into.putIfAbsent(name.lowercase(), MediaEntry(name, uri, isVideoName(name)))
                }
            }
        } catch (e: Exception) {
            // No permission or provider unavailable: direct files may still work.
        }
    }

    fun observeMedia(): Flow<List<MediaEntry>> = callbackFlow {
        fun reload() {
            trySend(loadMedia())
        }
        reload()

        val dir = mediaDir()
        val mask = FileObserver.CREATE or FileObserver.DELETE or FileObserver.MOVED_FROM or
            FileObserver.MOVED_TO or FileObserver.DELETE_SELF or FileObserver.MOVE_SELF
        val dirObserver = object : FileObserver(dir.absolutePath, mask) {
            override fun onEvent(event: Int, path: String?) {
                reload()
            }
        }
        if (dir.exists()) dirObserver.startWatching()

        // The folder itself may be created later; watch Documents for it.
        val parent = dir.parentFile
        val parentObserver = object : FileObserver(parent.absolutePath, mask) {
            override fun onEvent(event: Int, path: String?) {
                if (path == MEDIA_FOLDER) {
                    if (dir.exists()) dirObserver.startWatching()
                    reload()
                }
            }
        }
        parentObserver.startWatching()

        val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reload()
            }
        }
        val resolver = context.contentResolver
        listOf(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .forEach { uri -> resolver.registerContentObserver(uri, true, contentObserver) }

        awaitClose {
            dirObserver.stopWatching()
            parentObserver.stopWatching()
            resolver.unregisterContentObserver(contentObserver)
        }
    }.flowOn(Dispatchers.IO)

    private companion object {
        const val MEDIA_FOLDER = "Lumbre"
    }
}
