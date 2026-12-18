package ec.edu.unesum.lumbre.model

/** A sensor that has not written a fresh ts within this window is disconnected. */
const val STALE_MS = 60_000L

enum class SensorStatus { OCCUPIED, FREE, DISCONNECTED }

/** Raw metadata stored at `sensors/device_<id>`. */
data class SensorMeta(
    val deviceId: String = "",
    val name: String? = null,
    val owner: String? = null,
    val blocked: Boolean = false,
)

/** Raw reading stored at `device_data/device_<id>`. */
data class DeviceReading(
    val presence: Boolean = false,
    val ts: Long? = null,
)

/** Display-ready sensor: metadata joined with its derived status. */
data class Sensor(
    val id: String,
    val name: String,
    val status: SensorStatus,
    val owner: String? = null,
)

/**
 * Normalizes a MAC the way the Flet app did: strip `device_`, uppercase,
 * keep hex digits only, then re-join into colon-separated pairs. A trailing
 * partial pair (odd-length input) is dropped.
 */
fun normalizeMac(value: String): String {
    val chars = value.removePrefix("device_").uppercase().filter { it in '0'..'9' || it in 'A'..'F' }
    return chars.chunked(2).filter { it.length == 2 }.joinToString(":")
}

/**
 * Reference time for status derivation. While the phone itself is offline,
 * statuses freeze at the last data arrival instead of flipping every
 * sensor to disconnected just because the phone was asleep.
 */
fun statusNowMs(nowMs: Long, connected: Boolean, lastDataAtMs: Long): Long =
    if (connected) nowMs else lastDataAtMs

fun deriveStatus(reading: DeviceReading?, nowMs: Long): SensorStatus {
    if (reading?.ts == null || nowMs - reading.ts > STALE_MS) return SensorStatus.DISCONNECTED
    return if (reading.presence) SensorStatus.OCCUPIED else SensorStatus.FREE
}

/**
 * Joins sensor metadata with readings, skipping blocked sensors and sensors
 * whose id does not match `device_<normalized MAC>` (same rule as the Flet app).
 */
fun buildSensors(
    sensors: Map<String, SensorMeta>,
    readings: Map<String, DeviceReading>,
    nowMs: Long,
): List<Sensor> = sensors.entries.mapNotNull { (sensorId, meta) ->
    val deviceId = normalizeMac(meta.deviceId)
    if (meta.blocked || sensorId != "device_$deviceId") {
        null
    } else {
        Sensor(
            id = sensorId,
            name = meta.name ?: sensorId,
            status = deriveStatus(readings[sensorId], nowMs),
            owner = meta.owner,
        )
    }
}
