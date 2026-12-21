package ec.edu.unesum.lumbre.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import ec.edu.unesum.lumbre.BuildConfig
import ec.edu.unesum.lumbre.model.DeviceReading
import ec.edu.unesum.lumbre.model.SensorMeta
import ec.edu.unesum.lumbre.model.normalizeMac
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Raw snapshots of both nodes; status derivation happens in the ViewModel. */
data class RawSensors(
    val sensors: Map<String, SensorMeta>,
    val readings: Map<String, DeviceReading>,
)

class SensorRepository(
    private val database: FirebaseDatabase = FirebaseDatabase.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val backendBaseUrl: String = BuildConfig.BACKEND_BASE_URL,
) {

    fun observeRaw(): Flow<RawSensors> {
        val sensors = childFlow("sensors") { snapshot ->
            snapshot.mapChildren { value ->
                SensorMeta(
                    deviceId = value["device_id"] as? String ?: "",
                    name = value["name"] as? String,
                    owner = value["owner"] as? String,
                    blocked = value["blocked"] as? Boolean ?: false,
                )
            }
        }
        val readings = childFlow("device_data") { snapshot ->
            snapshot.mapChildren { value ->
                DeviceReading(
                    presence = value["presence"] as? Boolean ?: false,
                    ts = (value["ts"] as? Number)?.toLong(),
                )
            }
        }
        return kotlinx.coroutines.flow.combine(sensors, readings) { s, r -> RawSensors(s, r) }
            .flowOn(Dispatchers.Default)
    }

    /** Emits the RTDB connection state for this device (`.info/connected`). */
    fun observeConnected(): Flow<Boolean> = callbackFlow {
        val ref = database.getReference(".info/connected")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(Boolean::class.java) ?: false)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    private fun <T> childFlow(
        path: String,
        mapper: (DataSnapshot) -> Map<String, T>,
    ): Flow<Map<String, T>> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(mapper(snapshot))
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        val ref = database.getReference(path)
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    private fun <T> DataSnapshot.mapChildren(
        child: (Map<String, Any?>) -> T,
    ): Map<String, T> {
        val result = mutableMapOf<String, T>()
        for (node in children) {
            @Suppress("UNCHECKED_CAST")
            val value = node.value as? Map<String, Any?> ?: continue
            result[node.key ?: continue] = child(value)
        }
        return result
    }

    /**
     * Signs in and checks the `admin` custom claim. Non-admin users are
     * signed back out (same behavior as the Flet app). The token is
     * force-refreshed so a newly granted claim is visible immediately.
     */
    suspend fun signInAdmin(email: String, password: String): Boolean {
        val result = auth.signInWithEmailAndPassword(email, password).await()
        val user = result.user ?: return false
        val claims = user.getIdToken(true).await().claims
        return if (claims["admin"] == true) {
            true
        } else {
            auth.signOut()
            false
        }
    }

    suspend fun isCurrentUserAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.getIdToken(true).await().claims["admin"] == true
    }

    fun signOut() = auth.signOut()

    fun currentUserEmail(): String? = auth.currentUser?.email

    suspend fun linkDevice(deviceId: String, name: String) {
        post(
            "/linkDevice",
            JSONObject()
                .put("device_id", normalizeMac(deviceId))
                .put("user_id_token", freshIdToken())
                .put("name", name),
        )
    }

    suspend fun unlinkDevice(deviceId: String) {
        post(
            "/unlinkDevice",
            JSONObject()
                .put("device_id", normalizeMac(deviceId))
                .put("user_id_token", freshIdToken()),
        )
    }

    private suspend fun freshIdToken(): String =
        auth.currentUser?.getIdToken(false)?.await()?.token
            ?: throw IOException("Not signed in")

    private suspend fun post(path: String, payload: JSONObject) {
        withContext(Dispatchers.IO) {
            val connection = URL(backendBaseUrl.trimEnd('/') + path)
                .openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.setRequestProperty("Content-Type", "application/json")
                connection.doOutput = true
                connection.outputStream.use { it.write(payload.toString().toByteArray()) }
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.readText().orEmpty()
                if (code !in 200..299) throw IOException("HTTP $code: $body")
            } finally {
                connection.disconnect()
            }
        }
    }
}
